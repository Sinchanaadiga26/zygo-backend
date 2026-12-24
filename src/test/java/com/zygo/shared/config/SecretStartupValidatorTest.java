package com.zygo.shared.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SecretStartupValidatorTest {

    @Test
    void allowsDefaultsInDevProfile() {
        var env = new MockEnvironment();
        env.setActiveProfiles("dev");
        SecretStartupValidator validator = new SecretStartupValidator(env,
            "zygo-dev-secret-key-must-be-at-least-32-bytes-long-123456",
            "rzp_test_webhook_secret",
            "dev-webhook-secret"
        );

        assertDoesNotThrow(validator::afterSingletonsInstantiated);
    }

    @Test
    void failsFastInProdOnPlaceholderSecrets() {
        var env = new MockEnvironment();
        env.setActiveProfiles("prod");
        SecretStartupValidator validator = new SecretStartupValidator(env,
            "zygo-dev-secret-key-must-be-at-least-32-bytes-long-123456",
            "rzp_test_webhook_secret",
            "dev-webhook-secret"
        );

        assertThrows(IllegalStateException.class, validator::afterSingletonsInstantiated);
    }
}