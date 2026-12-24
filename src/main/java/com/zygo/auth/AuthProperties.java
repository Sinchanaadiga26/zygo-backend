package com.zygo.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "zygo.security.auth")
public record AuthProperties(
    Duration otpTtl,
    Duration otpResendCooldown,
    int otpMaxAttempts,
    String otpHashPepper,
    Duration accessTokenTtl,
    Duration refreshTokenTtl,
    String refreshTokenPepper
) {
    public AuthProperties {
        otpTtl = otpTtl != null ? otpTtl : Duration.ofMinutes(5);
        otpResendCooldown = otpResendCooldown != null ? otpResendCooldown : Duration.ofSeconds(60);
        otpMaxAttempts = otpMaxAttempts > 0 ? otpMaxAttempts : 5;
        otpHashPepper = otpHashPepper != null ? otpHashPepper : "";
        accessTokenTtl = accessTokenTtl != null ? accessTokenTtl : Duration.ofMinutes(15);
        refreshTokenTtl = refreshTokenTtl != null ? refreshTokenTtl : Duration.ofDays(30);
        refreshTokenPepper = refreshTokenPepper != null ? refreshTokenPepper : "";
    }
}