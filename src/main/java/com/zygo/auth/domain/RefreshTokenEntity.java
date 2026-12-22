package com.zygo.auth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
public class RefreshTokenEntity {
    /*
     * This entity represents a refresh-token database record.
     *
     * Raw refresh tokens are never stored here. AuthService stores
     * SHA-256(rawRefresh) in tokenHash and returns the raw value only inside
     * the login or refresh HTTP response.
     *
     * Security states:
     *   revoked=false and expiresAt in the future  -> usable
     *   revoked=true                             -> no longer usable
     *   expiresAt before now                     -> expired
     */
    @Id
    private UUID id;
    private UUID userId;
    @Column(nullable = false, unique = true)
    private String tokenHash;
    private Instant expiresAt;
    private boolean revoked;
    private Instant createdAt = Instant.now();
}
