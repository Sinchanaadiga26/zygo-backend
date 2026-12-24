package com.zygo.auth;

import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class AuthDevConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    @Profile({"dev", "test"})
    public OtpSender loggingOtpSender() {
        return (target, code) -> System.out.println("[DEV OTP] " + target + " -> " + code);
    }

    @Bean
    @Profile({"dev", "test"})
    public AuthUserPort inMemoryAuthUserPort() {
        var users = new ConcurrentHashMap<String, UUID>();
        var versions = new ConcurrentHashMap<UUID, AtomicInteger>();
        return new AuthUserPort() {
            @Override
            public UUID findOrCreateUserIdByTarget(String normalizedTarget) {
                UUID id = users.computeIfAbsent(normalizedTarget, k -> UUID.randomUUID());
                versions.computeIfAbsent(id, k -> new AtomicInteger(0));
                return id;
            }

            @Override
            public int currentTokenVersion(UUID userId) {
                return versions.computeIfAbsent(userId, k -> new AtomicInteger(0)).get();
            }

            @Override
            public void incrementTokenVersion(UUID userId) {
                versions.computeIfAbsent(userId, k -> new AtomicInteger(0)).incrementAndGet();
            }
        };
    }
}