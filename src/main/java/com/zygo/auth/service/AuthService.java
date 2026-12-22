package com.zygo.auth.service;

import com.zygo.auth.domain.RefreshTokenEntity;
import com.zygo.auth.infrastructure.Msg91OtpClient;
import com.zygo.auth.repository.RefreshTokenRepository;
import com.zygo.shared.exception.BusinessException;
import com.zygo.shared.security.JwtService;
import com.zygo.user.api.UserFacade;
import com.zygo.user.api.UserSummaryDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final StringRedisTemplate redis;
    private final Msg91OtpClient otpClient;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshRepo;
    private final UserFacade userFacade;
    private final long refreshTtlDays;

    public AuthService(
            StringRedisTemplate redis,
            Msg91OtpClient otpClient,
            JwtService jwtService,
            RefreshTokenRepository refreshRepo,
            UserFacade userFacade,
            @Value("${zygo.security.refresh-token-days:30}") long refreshTtlDays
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
            throw new BusinessException(
                    "OTP_COOLDOWN",
                    "Please wait before requesting another OTP",
                    HttpStatus.TOO_MANY_REQUESTS
            );
        }

        String otp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String otpKey = "otp:code:" + normalizedPhone;
        String attemptsKey = "otp:attempts:" + normalizedPhone;

        redis.opsForValue().set(otpKey, sha256(otp), OTP_TTL);
        redis.delete(attemptsKey);
        redis.opsForValue().set(cooldownKey, "1", RESEND_COOLDOWN);

        otpClient.sendOtp(normalizedPhone, otp);
    }

    @Transactional
    public Map<String, Object> verifyOtp(String phoneE164, String otp) {
        String normalizedPhone = normalizePhone(phoneE164);
        String otpKey = "otp:code:" + normalizedPhone;
        String attemptsKey = "otp:attempts:" + normalizedPhone;

        String expectedHash = redis.opsForValue().get(otpKey);
        if (expectedHash == null || otp == null || otp.isBlank()) {
            throw new BusinessException("INVALID_OTP", "Invalid OTP code", HttpStatus.UNAUTHORIZED);
        }

        String actualHash = sha256(otp.trim());
        if (!MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                actualHash.getBytes(StandardCharsets.UTF_8)
        )) {
            Long attempts = redis.opsForValue().increment(attemptsKey);
            if (attempts != null && attempts == 1L) {
                redis.expire(attemptsKey, OTP_TTL);
            }
            if (attempts != null && attempts >= MAX_OTP_ATTEMPTS) {
                redis.delete(otpKey);
                redis.delete(attemptsKey);
            }
            throw new BusinessException("INVALID_OTP", "Invalid OTP code", HttpStatus.UNAUTHORIZED);
        }

        redis.delete(otpKey);
        redis.delete(attemptsKey);
        redis.delete("otp:cooldown:" + normalizedPhone);
UUID userId = userFacade.findOrCreateUserByPhone(normalizedPhone);
UserSummaryDto user = userFacade.getUserSummary(userId);
return issueTokens(user.id(), normalizedPhone, resolveRole(user));
       
    }

    @Transactional
    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException("INVALID_REFRESH_TOKEN", "Refresh token is required", HttpStatus.UNAUTHORIZED);
        }

        String hash = sha256(refreshToken.trim());
        RefreshTokenEntity existing = refreshRepo.findByTokenHash(hash)
                .filter(rt -> !rt.isRevoked())
                .filter(rt -> rt.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new BusinessException(
                        "INVALID_REFRESH_TOKEN",
                        "Refresh token is invalid or expired",
                        HttpStatus.UNAUTHORIZED
                ));

        existing.setRevoked(true);
        refreshRepo.save(existing);
UUID userId = existing.getUserId();
UserSummaryDto user = userFacade.getUserSummary(userId);
String phone = userFacade.getPhoneByUserId(userId);
return issueTokens(userId, phone, resolveRole(user));
         }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        String hash = sha256(refreshToken.trim());
        refreshRepo.findByTokenHash(hash)
                .filter(rt -> !rt.isRevoked())
                .ifPresent(rt -> {
                    rt.setRevoked(true);
                    refreshRepo.save(rt);
                });
    }

    private Map<String, Object> issueTokens(UUID userId, String phone, String role) {
        String accessToken = jwtService.generateAccessToken(userId, phone, role);

        String rawRefresh = UUID.randomUUID() + "." + UUID.randomUUID();
        Instant now = Instant.now();

        RefreshTokenEntity rt = new RefreshTokenEntity();
        rt.setId(UUID.randomUUID());
        rt.setUserId(userId);
        rt.setTokenHash(sha256(rawRefresh));
        rt.setRevoked(false);
        rt.setCreatedAt(now);
        rt.setExpiresAt(now.plus(Duration.ofDays(refreshTtlDays)));
        refreshRepo.save(rt);

        return Map.of(
                "tokenType", "Bearer",
                "accessToken", accessToken,
                "refreshToken", rawRefresh,
                "role", role,
                "userId", userId
        );
    }

    private String resolveRole(UserSummaryDto user) {
        if (user == null) {
            return "USER";
        }
        try {
            var roleMethod = user.getClass().getMethod("role");
            Object val = roleMethod.invoke(user);
            if (val != null && !val.toString().isBlank()) {
                return val.toString();
            }
        } catch (ReflectiveOperationException ignored) {
            // Fall back to default role when DTO has no role accessor
        }
        return "USER";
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
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash value", e);
        }
    }
}