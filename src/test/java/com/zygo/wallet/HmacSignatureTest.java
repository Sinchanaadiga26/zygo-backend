package com.zygo.wallet;

import com.zygo.wallet.infrastructure.RazorpaySignatureVerifier;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HmacSignatureTest {
    @Test
    void verifiesValidAndRejectsInvalidSignature() throws Exception {
        String secret = "test_secret";
        String payload = "{\"paymentId\":\"pay_123\"}";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));

        RazorpaySignatureVerifier verifier = new RazorpaySignatureVerifier(secret);
        assertTrue(verifier.verify(payload, sig));
        assertFalse(verifier.verify(payload, "invalid_sig"));
    }
}
