package com.zygo.auth.service;

import com.zygo.auth.domain.RefreshTokenEntity;
import com.zygo.auth.infrastructure.Msg91OtpClient;
import com.zygo.auth.repository.RefreshTokenRepository;
import com.zygo.shared.exception.BusinessException;
import com.zygo.shared.security.JwtService;
import com.zygo.user.api.UserFacade;
import com.zygo.user.api.UserSummaryDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_OTP_ATTEMPTS = 5;

    private final StringRedisTemplate redis;
    private final Msg91OtpClient otpClient;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshRepo;
    private final UserFacade userFacade;
    private final long refreshTtlDays;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            StringRedisTemplate redis,
            Msg91OtpClient otpClient,
            JwtService jwtService,
            RefreshTokenRepository refreshRepo,
            UserFacade userFacade,
            @Value("${zygo.jwt.refresh-ttl-days:30}") long refreshTtlDays
    ) {
        this.redis = redis;
        this.otpClient = otpClient;
        this.jwtService = jwtService;
        this.refreshRepo = refreshRepo;
        this.userFacade = userFacade;
        this.refreshTtlDays = refreshTtlDays;
    }

    public void sendOtp(String phoneE164) {
        requestOtp(phoneE164);
    }

    public void requestOtp(String phoneE164) {
        String normalizedPhone = normalizePhone(phoneE164);
        String cooldownKey = "otp:cooldown:" + normalizedPhone;
        if (Boolean.TRUE.equals(redis.hasKey(cooldownKey))) {
            throw new BusinessException("OTP_COOLDOWN", "Please wait before requesting another OTP", HttpStatus.TOO_MANY_REQUESTS);
        }

        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        String otpKey = "otp:code:" + normalizedPhone;
        String attemptsKey = "otp:attempts:" + normalizedPhone;

        redis.opsForValue().set(otpKey, sha256(otp), OTP_TTL);
        redis.opsForValue().set(attemptsKey, "0", OTP_TTL);
        redis.opsForValue().set(cooldownKey, "1", RESEND_COOLDOWN);

        otpClient.sendOtp(normalizedPhone, otp);
    }

    @Transactional
    public Map<String, Object> verifyOtp(String phoneE164, String otp) {
        String normalizedPhone = normalizePhone(phoneE164);
        String otpKey = "otp:code:" + normalizedPhone;
        String attemptsKey = "otp:attempts:" + normalizedPhone;

        String expectedHash = redis.opsForValue().get(otpKey);
        if (expectedHash == null) {
            throw new BusinessException("OTP_EXPIRED", "OTP is invalid or expired", HttpStatus.UNAUTHORIZED);
        }

        String attemptsRaw = redis.opsForValue().get(attemptsKey);
        int attempts = attemptsRaw == null ? 0 : Integer.parseInt(attemptsRaw);
        if (attempts >= MAX_OTP_ATTEMPTS) {
            redis.delete(otpKey);
            throw new BusinessException("OTP_LOCKED", "Too many invalid OTP attempts", HttpStatus.TOO_MANY_REQUESTS);
        }

        if (!MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                sha256(otp).getBytes(StandardCharsets.UTF_8)
        )) {
            redis.opsForValue().increment(attemptsKey);
            throw new BusinessException("INVALID_OTP", "Invalid OTP code", HttpStatus.UNAUTHORIZED);
        }

        redis.delete(otpKey);
        redis.delete(attemptsKey);
        redis.delete("otp:cooldown:" + normalizedPhone);

        UUID userId = userFacade.findOrCreateUserByPhone(normalizedPhone);
        UserSummaryDto user = userFacade.getUserSummary(userId);
        return issueTokens(user.id(), resolveRole(user));
    }

    @Transactional
    public Map<String, Object> refresh(String refreshToken) {
        String hash = sha256(refreshToken);
        RefreshTokenEntity entity = refreshRepo.findByTokenHash(hash)
                .filter(rt -> !rt.isRevoked())
                .orElseThrow(() -> new BusinessException("INVALID_REFRESH", "Refresh token revoked or invalid", HttpStatus.UNAUTHORIZED));

        if (entity.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException("REFRESH_EXPIRED", "Refresh token expired", HttpStatus.UNAUTHORIZED);
        }

        entity.setRevoked(true);
        refreshRepo.save(entity);

        UserSummaryDto user = userFacade.getUserSummary(entity.getUserId());
        return issueTokens(user.id(), resolveRole(user));
    }

    @Transactional
    public void logout(String refreshToken) {
        String hash = sha256(refreshToken);
        refreshRepo.findByTokenHash(hash)
                .filter(rt -> !rt.isRevoked())
                .ifPresent(entity -> {
                    entity.setRevoked(true);
                    refreshRepo.save(entity);
                });
    }

    private String resolveRole(UserSummaryDto user) {
        return "USER";
    }

    private Map<String, Object> issueTokens(UUID userId, String role) {
        String accessToken = jwtService.generateAccessToken(userId, role);
        String rawRefresh = UUID.randomUUID() + "." + UUID.randomUUID();

        RefreshTokenEntity rt = new RefreshTokenEntity();
        rt.setId(UUID.randomUUID());
        rt.setUserId(userId);
        rt.setTokenHash(sha256(rawRefresh));
        rt.setExpiresAt(Instant.now().plus(Duration.ofDays(refreshTtlDays)));
        rt.setRevoked(false);
        refreshRepo.save(rt);

        return Map.of(
                "accessToken", accessToken,
                "refreshToken", rawRefresh,
                "tokenType", "Bearer",
                "userId", userId,
                "role", role
        );
    }

    private String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new BusinessException("INVALID_PHONE", "Phone number is required", HttpStatus.BAD_REQUEST);
        }
        return phone.trim();
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}