package com.zygo.payout.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zygo.payout.Payout;
import com.zygo.payout.PayoutRepository;
import com.zygo.payout.PayoutService;
import com.zygo.payout.PayoutStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payouts/webhooks")
public class PayoutWebhookController {

    private final PayoutRepository payoutRepository;
    private final PayoutService payoutService;
    private final ObjectMapper objectMapper;
    private final byte[] webhookSecretBytes;

    public PayoutWebhookController(
            PayoutRepository payoutRepository,
            PayoutService payoutService,
            ObjectMapper objectMapper,
            @Value("${app.payouts.webhook-secret:}") String webhookSecret
    ) {
        this.payoutRepository = payoutRepository;
        this.payoutService = payoutService;
        this.objectMapper = objectMapper;
        this.webhookSecretBytes = webhookSecret == null
                ? new byte[0]
                : webhookSecret.trim().getBytes(StandardCharsets.UTF_8);
    }

    public record PayoutWebhookEvent(
        @NotNull UUID payoutId,
        @NotBlank String providerReference,
        @NotBlank String eventStatus, // SETTLED | FAILED
        String failureReason
    ) {}

    @PostMapping
    public ResponseEntity<Void> handleWebhook(
            @RequestHeader(value = "X-Payout-Signature", required = false) String signature,
            @RequestBody byte[] rawBody
    ) {
        if (webhookSecretBytes.length == 0 || !isValidSignature(rawBody, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        final PayoutWebhookEvent event;
        try {
            event = objectMapper.readValue(rawBody, PayoutWebhookEvent.class);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().build();
        }

        Payout payout = payoutRepository.findById(event.payoutId()).orElse(null);
        if (payout == null) {
            return ResponseEntity.notFound().build();
        }
        if (payout.getStatus() == PayoutStatus.SETTLED || payout.getStatus() == PayoutStatus.REVERSED) {
            return ResponseEntity.ok().build();
        }

        if ("SETTLED".equalsIgnoreCase(event.eventStatus())) {
            if (payout.getStatus() == PayoutStatus.INITIATED) {
                payoutService.markProcessing(payout.getId());
            }
            payoutService.markSettled(payout.getId(), event.providerReference());
        } else if ("FAILED".equalsIgnoreCase(event.eventStatus())) {
            if (payout.getStatus() == PayoutStatus.INITIATED) {
                payoutService.markProcessing(payout.getId());
            }
            payoutService.markFailed(
                payout.getId(),
                event.failureReason() != null ? event.failureReason() : "provider_failed",
                Duration.ofMinutes(5)
            );
        } else {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok().build();
    }

    private boolean isValidSignature(byte[] rawBody, String signatureHeader) {
        if (rawBody == null || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecretBytes, "HmacSHA256"));
            String expectedHex = HexFormat.of().formatHex(mac.doFinal(rawBody));
            byte[] expected = expectedHex.getBytes(StandardCharsets.US_ASCII);
            byte[] actual = signatureHeader.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception ex) {
            return false;
        }
    }
}