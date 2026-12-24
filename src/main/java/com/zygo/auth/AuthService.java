package com.zygo.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthProperties properties;
    private final OtpChallengeRepository otpRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthUserPort userPort;
    private final OtpSender otpSender;
    private final TokenService tokenService;
    private final Clock clock;

    public AuthService(
            AuthProperties properties,
            OtpChallengeRepository otpRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuthUserPort userPort,
            OtpSender otpSender,
            TokenService tokenService,
            Clock clock
    ) {
        this.properties = properties;
        this.otpRepository = otpRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.userPort = userPort;
        this.otpSender = otpSender;
        this.tokenService = tokenService;
        this.clock = clock;
    }

    public record TokenPair(String accessToken, String refreshToken, long expiresInSeconds) {}

    public static class AuthException extends RuntimeException {
        public AuthException(String message) { super(message); }
    }

    public static class RateLimitedException extends AuthException {
        public RateLimitedException(String message) { super(message); }
    }

    private record IssuedSession(RefreshToken record, TokenPair pair) {}

    @Transactional
    public void requestOtp(String rawTarget) {
        String target = normalizeTarget(rawTarget);
        Instant now = clock.instant();

        otpRepository.findTopByTargetOrderByCreatedAtDesc(target).ifPresent(latest -> {
            Instant earliestNext = latest.getCreatedAt().plus(properties.otpResendCooldown());
            if (now.isBefore(earliestNext)) {
                throw new RateLimitedException("OTP resend cooldown active");
            }
        });

        String code = tokenService.generateSixDigitOtp();
        OtpChallenge challenge = new OtpChallenge(
            UUID.randomUUID(),
            target,
            tokenService.hashOtp(target, code),
            now,
            now.plus(properties.otpTtl()),
            properties.otpMaxAttempts()
        );
        otpRepository.save(challenge);
        otpSender.sendOtp(target, code);
    }

    @Transactional
    public TokenPair verifyOtp(String rawTarget, String code) {
        String target = normalizeTarget(rawTarget);
        Instant now = clock.instant();

        OtpChallenge challenge = otpRepository.findTopByTargetOrderByCreatedAtDesc(target)
            .orElseThrow(() -> new AuthException("Invalid or expired OTP"));

        if (challenge.isConsumed() || challenge.isExpired(now)) {
            throw new AuthException("Invalid or expired OTP");
        }
        if (challenge.isLocked()) {
            throw new RateLimitedException("OTP attempt limit reached");
        }

        String expectedHash = tokenService.hashOtp(target, code);
        if (!tokenService.constantTimeEquals(challenge.getOtpHash(), expectedHash)) {
            challenge.incrementAttempts();
            otpRepository.save(challenge);
            throw new AuthException("Invalid OTP");
        }

        challenge.markConsumed(now);
        otpRepository.save(challenge);

        UUID userId = userPort.findOrCreateUserIdByTarget(target);
        UUID familyId = UUID.randomUUID();
        return issueSession(userId, familyId, now).pair();
    }

    @Transactional
    public TokenPair refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        String hash = tokenService.hashRefreshToken(rawRefreshToken);

        RefreshToken current = refreshTokenRepository.findByTokenHash(hash)
            .orElseThrow(() -> new AuthException("Invalid refresh token"));

        if (current.isRotated() || current.isRevoked()) {
            refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
            throw new AuthException("Refresh token reuse detected; session family revoked");
        }

        if (current.isExpired(now)) {
            current.revoke(now);
            refreshTokenRepository.save(current);
            throw new AuthException("Refresh token expired");
        }

        IssuedSession next = issueSession(current.getUserId(), current.getFamilyId(), now);
        current.markRotated(next.record().getId(), now);
        refreshTokenRepository.save(current);
        return next.pair();
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        refreshTokenRepository.findByTokenHash(tokenService.hashRefreshToken(rawRefreshToken))
            .ifPresent(token -> refreshTokenRepository.revokeFamily(token.getFamilyId(), now));
    }

    @Transactional
    public void logoutAll(UUID userId) {
        Instant now = clock.instant();
        refreshTokenRepository.revokeAllForUser(userId, now);
        userPort.incrementTokenVersion(userId);
    }

    private IssuedSession issueSession(UUID userId, UUID familyId, Instant now) {
        String rawRefresh = tokenService.generateOpaqueRefreshToken();
        RefreshToken entity = new RefreshToken(
            UUID.randomUUID(),
            userId,
            familyId,
            tokenService.hashRefreshToken(rawRefresh),
            now,
            now.plus(properties.refreshTokenTtl())
        );
        refreshTokenRepository.save(entity);

        int version = userPort.currentTokenVersion(userId);
        String accessToken = tokenService.issueAccessToken(userId, version, now);
        TokenPair pair = new TokenPair(accessToken, rawRefresh, properties.accessTokenTtl().toSeconds());
        return new IssuedSession(entity, pair);
    }

    private String normalizeTarget(String rawTarget) {
        if (rawTarget == null || rawTarget.isBlank()) {
            throw new AuthException("Target is required");
        }
        return rawTarget.trim().toLowerCase(Locale.ROOT);
    }
}