package com.zygo.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthProperties properties;
    private final byte[] jwtSecretBytes;

    public TokenService(
            AuthProperties properties,
            @Value("${zygo.security.jwt-secret:}") String jwtSecret
    ) {
        this.properties = properties;
        this.jwtSecretBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
    }

    public String generateSixDigitOtp() {
        int value = RANDOM.nextInt(1_000_000);
        return String.format("%06d", value);
    }

    public String hashOtp(String target, String otpCode) {
        return hmacSha256Hex(properties.otpHashPepper(), target + ":" + otpCode);
    }

    public String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashRefreshToken(String rawToken) {
        return hmacSha256Hex(properties.refreshTokenPepper(), rawToken);
    }

    public boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
            a.getBytes(StandardCharsets.UTF_8),
            b.getBytes(StandardCharsets.UTF_8)
        );
    }

    public String issueAccessToken(UUID userId, int tokenVersion, Instant now) {
        if (jwtSecretBytes == null || jwtSecretBytes.length < 32) {
            throw new IllegalStateException("zygo.security.jwt-secret must be at least 32 bytes for HS256");
        }
        SecretKey key = Keys.hmacShaKeyFor(jwtSecretBytes);
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        return Jwts.builder()
            .subject(userId.toString())
            .claim("ver", tokenVersion)
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiresAt))
            .signWith(key, Jwts.SIG.HS256)
            .compact();
    }

    private String hmacSha256Hex(String pepper, String value) {
        try {
            byte[] keyBytes = (pepper != null ? pepper : "").getBytes(StandardCharsets.UTF_8);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA256"));
            byte[] digest = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }
}