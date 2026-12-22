package com.zygo.wallet.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class RazorpaySignatureVerifier {

    private final byte[] secretBytes;

    public RazorpaySignatureVerifier(
            @Value("${zygo.payment.razorpay-webhook-secret:}") String webhookSecret
    ) {
        this.secretBytes = webhookSecret == null
                ? new byte[0]
                : webhookSecret.trim().getBytes(StandardCharsets.UTF_8);
    }

    public boolean isConfigured() {
        return secretBytes.length > 0;
    }

    public boolean verify(String payload, String signatureHeader) {
        if (payload == null) {
            return false;
        }
        return isValid(payload.getBytes(StandardCharsets.UTF_8), signatureHeader);
    }

    public boolean isValid(byte[] rawPayload, String signatureHeader) {
        if (rawPayload == null || secretBytes.length == 0 || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            String expectedHex = HexFormat.of().formatHex(mac.doFinal(rawPayload));
            return MessageDigest.isEqual(
                    expectedHex.getBytes(StandardCharsets.US_ASCII),
                    signatureHeader.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII)
            );
        } catch (Exception ex) {
            return false;
        }
    }
}