package com.zygo.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!dev & !test")
public class ProdOtpSenderConfig {

    @Bean
    public OtpSender prodOtpSender() {
        return (target, code) -> {
            // Wire SMS/email SDK here; never log raw OTP codes in prod.
            throw new IllegalStateException("Production OtpSender is not configured");
        };
    }
}