package com.zygo.auth;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

    static class MutableClock extends Clock {
        private Instant current;
        MutableClock(Instant start) { this.current = start; }
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return current; }
    }

    static OtpChallengeRepository fakeOtpRepo(Map<UUID, OtpChallenge> store) {
        return (OtpChallengeRepository) Proxy.newProxyInstance(
            OtpChallengeRepository.class.getClassLoader(),
            new Class<?>[]{OtpChallengeRepository.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "save" -> {
                    OtpChallenge entity = (OtpChallenge) args[0];
                    store.put(entity.getId(), entity);
                    yield entity;
                }
                case "findTopByTargetOrderByCreatedAtDesc" -> {
                    String target = (String) args[0];
                    yield store.values().stream()
                        .filter(c -> c.getTarget().equals(target))
                        .reduce((first, second) -> second);
                }
                case "findById" -> Optional.ofNullable(store.get((UUID) args[0]));
                case "toString" -> "FakeOtpRepo";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException("Unexpected call: " + method.getName());
            }
        );
    }

    static RefreshTokenRepository fakeRefreshRepo(Map<UUID, RefreshToken> store) {
        return (RefreshTokenRepository) Proxy.newProxyInstance(
            RefreshTokenRepository.class.getClassLoader(),
            new Class<?>[]{RefreshTokenRepository.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "save" -> {
                    RefreshToken entity = (RefreshToken) args[0];
                    store.put(entity.getId(), entity);
                    yield entity;
                }
                case "findByTokenHash" -> {
                    String hash = (String) args[0];
                    yield store.values().stream().filter(t -> t.getTokenHash().equals(hash)).findFirst();
                }
                case "revokeFamily" -> {
                    UUID familyId = (UUID) args[0];
                    Instant at = (Instant) args[1];
                    int count = 0;
                    for (RefreshToken t : store.values()) {
                        if (t.getFamilyId().equals(familyId) && !t.isRevoked()) {
                            t.revoke(at);
                            count++;
                        }
                    }
                    yield count;
                }
                case "revokeAllForUser" -> {
                    UUID userId = (UUID) args[0];
                    Instant at = (Instant) args[1];
                    int count = 0;
                    for (RefreshToken t : store.values()) {
                        if (t.getUserId().equals(userId) && !t.isRevoked()) {
                            t.revoke(at);
                            count++;
                        }
                    }
                    yield count;
                }
                case "toString" -> "FakeRefreshRepo";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException("Unexpected call: " + method.getName());
            }
        );
    }

    @Test
    void reuseOfRotatedRefreshTokenRevokesFamily() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-24T00:00:00Z"));
        AuthProperties props = new AuthProperties(
            Duration.ofMinutes(5), Duration.ofSeconds(60), 3, "otp-pepper",
            Duration.ofMinutes(15), Duration.ofDays(30), "refresh-pepper"
        );
        OtpChallengeRepository otpRepo = fakeOtpRepo(new LinkedHashMap<>());
        RefreshTokenRepository refreshRepo = fakeRefreshRepo(new LinkedHashMap<>());
        Map<String, UUID> users = new ConcurrentHashMap<>();
        Map<UUID, AtomicInteger> versions = new ConcurrentHashMap<>();
        List<String> sentOtps = new ArrayList<>();

        AuthUserPort userPort = new AuthUserPort() {
            public UUID findOrCreateUserIdByTarget(String t) {
                UUID id = users.computeIfAbsent(t, k -> UUID.randomUUID());
                versions.computeIfAbsent(id, k -> new AtomicInteger(0));
                return id;
            }
            public int currentTokenVersion(UUID userId) { return versions.get(userId).get(); }
            public void incrementTokenVersion(UUID userId) { versions.get(userId).incrementAndGet(); }
        };
        OtpSender sender = (target, code) -> sentOtps.add(code);

        TokenService tokens = new TokenService(props, "test-secret-key-at-least-32-bytes-long") {
            @Override
            public String issueAccessToken(UUID userId, int tokenVersion, Instant now) {
                return "jwt:" + userId + ":" + tokenVersion;
            }
        };

        AuthService service = new AuthService(props, otpRepo, refreshRepo, userPort, sender, tokens, clock);

        service.requestOtp("user@example.com");
        AuthService.TokenPair first = service.verifyOtp("user@example.com", sentOtps.get(0));
        AuthService.TokenPair second = service.refresh(first.refreshToken());

        assertNotEquals(first.refreshToken(), second.refreshToken());
        assertThrows(AuthService.AuthException.class, () -> service.refresh(first.refreshToken()));
        assertThrows(AuthService.AuthException.class, () -> service.refresh(second.refreshToken()));
    }
}