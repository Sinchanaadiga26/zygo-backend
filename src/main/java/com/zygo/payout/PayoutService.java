package com.zygo.payout;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PayoutService {

    private static final int MAX_ATTEMPTS = 5;

    private final PayoutRepository payoutRepository;

    public PayoutService(PayoutRepository payoutRepository) {
        this.payoutRepository = payoutRepository;
    }

    @Transactional
    public Payout initiate(UUID hostAccountId, UUID journalId, long amountPaise, String idempotencyKey) {
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("amountPaise must be positive");
        }
        return payoutRepository.findByIdempotencyKey(idempotencyKey).orElseGet(() -> {
            Payout payout = new Payout();
            payout.setHostAccountId(hostAccountId);
            payout.setJournalId(journalId);
            payout.setAmountPaise(amountPaise);
            payout.setIdempotencyKey(idempotencyKey);
            return payoutRepository.save(payout);
        });
    }

    @Transactional
    public Payout markProcessing(UUID payoutId) {
        Payout payout = lockPayout(payoutId);
        payout.transitionTo(PayoutStatus.PROCESSING);
        payout.setAttemptCount(payout.getAttemptCount() + 1);
        payout.setFailureReason(null);
        return payout;
    }

    @Transactional
    public Payout markSettled(UUID payoutId, String providerReference) {
        Payout payout = lockPayout(payoutId);
        payout.transitionTo(PayoutStatus.SETTLED);
        payout.setProviderReference(providerReference);
        payout.setNextRetryAt(null);
        return payout;
    }

    @Transactional
    public Payout markFailed(UUID payoutId, String failureReason, Duration retryBackoff) {
        Payout payout = lockPayout(payoutId);
        payout.transitionTo(PayoutStatus.FAILED);
        payout.setFailureReason(failureReason);
        payout.setNextRetryAt(
            payout.getAttemptCount() < MAX_ATTEMPTS
                ? Instant.now().plus(retryBackoff)
                : null
        );
        return payout;
    }

    @Transactional
    public Payout reverse(UUID payoutId, String reason) {
        Payout payout = lockPayout(payoutId);
        payout.transitionTo(PayoutStatus.REVERSED);
        payout.setFailureReason(reason);
        payout.setNextRetryAt(null);
        return payout;
    }

    private Payout lockPayout(UUID payoutId) {
        return payoutRepository.findByIdForUpdate(payoutId)
            .orElseThrow(() -> new IllegalArgumentException("Payout not found: " + payoutId));
    }
}