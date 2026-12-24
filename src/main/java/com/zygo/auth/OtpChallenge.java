package com.zygo.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "otp_challenges",
    indexes = {
        @Index(name = "idx_otp_target_created", columnList = "target,created_at")
    }
)
public class OtpChallenge {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, length = 160)
    private String target;

    @Column(name = "otp_hash", nullable = false, length = 128)
    private String otpHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OtpChallenge() {
    }

    public OtpChallenge(
            UUID id,
            String target,
            String otpHash,
            Instant createdAt,
            Instant expiresAt,
            int maxAttempts
    ) {
        this.id = id;
        this.target = target;
        this.otpHash = otpHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.maxAttempts = maxAttempts;
        this.attempts = 0;
    }

    public UUID getId() { return id; }
    public String getTarget() { return target; }
    public String getOtpHash() { return otpHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getConsumedAt() { return consumedAt; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean isConsumed() { return consumedAt != null; }
    public boolean isExpired(Instant now) { return !expiresAt.isAfter(now); }
    public boolean isLocked() { return attempts >= maxAttempts; }

    public void incrementAttempts() { this.attempts++; }

    public void markConsumed(Instant at) {
        if (this.consumedAt == null) {
            this.consumedAt = at;
        }
    }
}