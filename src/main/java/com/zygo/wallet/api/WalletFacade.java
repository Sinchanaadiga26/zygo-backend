package com.zygo.wallet.api;

import java.util.UUID;

public interface WalletFacade {
    void ensureAccount(UUID userId);
    void holdFare(UUID guestId, long amountPaise, String referenceId, String idempotencyKey);
    void releaseFare(UUID guestId, long amountPaise, String referenceId, String idempotencyKey);
    void settleRide(UUID guestId, UUID hostId, long farePaise, long platformFeePaise, String referenceId, String idempotencyKey);
    void creditTopup(UUID userId, long amountPaise, String referenceId, String idempotencyKey);
    void debitPayout(UUID hostId, long amountPaise, String upiId, String idempotencyKey);
    void applyPenalty(UUID guestId, UUID hostId, long penaltyPaise, String referenceId, String idempotencyKey);
}
