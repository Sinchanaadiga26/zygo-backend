package com.zygo.shared.config;

import java.util.Arrays;
import java.util.Set;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class SecretStartupValidator implements SmartInitializingSingleton {

    private static final Set<String> FORBIDDEN_VALUES = Set.of(
        "zygo-dev-secret-key-must-be-at-least-32-bytes-long-123456",
        "rzp_test_webhook_secret",
        "dev-webhook-secret"
    );

    private final Environment environment;
    private final String jwtSecret;
    private final String razorpayWebhookSecret;
    private final String payoutWebhookSecret;

    public SecretStartupValidator(
            Environment environment,
            @Value("${zygo.security.jwt-secret:}") String jwtSecret,
            @Value("${zygo.payment.razorpay-webhook-secret:}") String razorpayWebhookSecret,
            @Value("${app.payouts.webhook-secret:}") String payoutWebhookSecret
    ) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.razorpayWebhookSecret = razorpayWebhookSecret;
        this.payoutWebhookSecret = payoutWebhookSecret;
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean isDev = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> p.equalsIgnoreCase("dev") || p.equalsIgnoreCase("test"));
        if (isDev) {
            return;
        }
        requireStrongSecret("zygo.security.jwt-secret", jwtSecret);
        requireStrongSecret("zygo.payment.razorpay-webhook-secret", razorpayWebhookSecret);
        requireStrongSecret("app.payouts.webhook-secret", payoutWebhookSecret);
    }

    private void requireStrongSecret(String name, String value) {
        if (value == null || value.isBlank() || FORBIDDEN_VALUES.contains(value.trim())) {
            throw new IllegalStateException("Missing or insecure secret for " + name + " outside dev/test profile");
        }
    }
}