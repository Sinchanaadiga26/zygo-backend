package com.zygo.payment.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks/razorpay")
public class RazorpayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(RazorpayWebhookController.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String DEDUP_KEY_PREFIX = "zygo:webhook:razorpay:event:";
    private static final Duration DEDUP_TTL = Duration.ofDays(7);

    private final String webhookSecret;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    public RazorpayWebhookController(
            @Value("${zygo.payment.razorpay-webhook-secret:}") String webhookSecret,
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate
    ) {
        this.webhookSecret = webhookSecret;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    @PostMapping
    public ResponseEntity<?> handleWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventIdHeader,
            @RequestBody byte[] rawBody
    ) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            log.error("Razorpay webhook secret is not configured");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("ok", false, "error", "WEBHOOK_SECRET_NOT_CONFIGURED"));
        }

        if (signature == null || signature.isBlank() || !verifySignature(rawBody, signature.trim())) {
            log.warn("Invalid or missing X-Razorpay-Signature header");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("ok", false, "error", "INVALID_SIGNATURE"));
        }

        final JsonNode payload;
        try {
            payload = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            log.warn("Malformed Razorpay webhook JSON payload", ex);
            return ResponseEntity.badRequest()
                    .body(Map.of("ok", false, "error", "INVALID_PAYLOAD"));
        }

        String eventId = resolveEventId(eventIdHeader, payload, rawBody);
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(DEDUP_KEY_PREFIX + eventId, "PROCESSED", DEDUP_TTL);

        if (!Boolean.TRUE.equals(acquired)) {
            log.info("Duplicate Razorpay webhook ignored: eventId={}", eventId);
            return ResponseEntity.ok(Map.of("ok", true, "duplicate", true, "eventId", eventId));
        }

        try {
            String eventType = payload.path("event").asText("");
            String paymentId = payload.path("payload")
                    .path("payment")
                    .path("entity")
                    .path("id")
                    .asText("");

            log.info("Verified Razorpay webhook: eventId={}, event={}, paymentId={}",
                    eventId, eventType, paymentId);

            return ResponseEntity.ok(Map.of("ok", true, "eventId", eventId));
        } catch (Exception ex) {
            redisTemplate.delete(DEDUP_KEY_PREFIX + eventId);
            log.error("Failed processing Razorpay webhook: eventId={}", eventId, ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("ok", false, "error", "PROCESSING_FAILED"));
        }
    }

    private boolean verifySignature(byte[] rawBody, String expectedHex) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGORITHM
            );
            mac.init(keySpec);
            byte[] computed = mac.doFinal(rawBody);
            String computedHex = HexFormat.of().formatHex(computed);

            byte[] computedBytes = computedHex.toLowerCase().getBytes(StandardCharsets.US_ASCII);
            byte[] expectedBytes = expectedHex.toLowerCase().getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(computedBytes, expectedBytes);
        } catch (Exception ex) {
            log.error("Error computing Razorpay HMAC-SHA256 signature", ex);
            return false;
        }
    }

    private String resolveEventId(String eventIdHeader, JsonNode payload, byte[] rawBody) {
        if (eventIdHeader != null && !eventIdHeader.isBlank()) {
            return eventIdHeader.trim();
        }
        String eventType = payload.path("event").asText("");
        String paymentId = payload.path("payload").path("payment").path("entity").path("id").asText("");
        String orderId = payload.path("payload").path("payment").path("entity").path("order_id").asText("");
        if (!eventType.isBlank() && (!paymentId.isBlank() || !orderId.isBlank())) {
            return eventType + ":" + paymentId + ":" + orderId;
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawBody);
            return "sha256:" + HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            return "raw:" + rawBody.length;
        }
    }
}