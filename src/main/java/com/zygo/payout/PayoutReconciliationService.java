package com.zygo.payout;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PayoutReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(PayoutReconciliationService.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration DEFAULT_BACKOFF = Duration.ofMinutes(5);

    private final PayoutRepository payoutRepository;
    private final PayoutService payoutService;

    public PayoutReconciliationService(PayoutRepository payoutRepository, PayoutService payoutService) {
        this.payoutRepository = payoutRepository;
        this.payoutService = payoutService;
    }

    @Scheduled(fixedDelayString = "${app.payouts.reconcile-delay-ms:60000}")
    public void scheduledReconcile() {
        reconcileRetries(Instant.now());
    }

    @Transactional
    public int reconcileRetries(Instant now) {
        List<Payout> due = payoutRepository.findRetryable(now, MAX_ATTEMPTS);
        int requeued = 0;
        for (Payout payout : due) {
            try {
                payoutService.markProcessing(payout.getId());
                requeued++;
            } catch (Exception ex) {
                log.warn("Failed to requeue payout {} for retry: {}", payout.getId(), ex.getMessage());
                payoutService.markFailed(payout.getId(), ex.getMessage(), DEFAULT_BACKOFF);
            }
        }
        return requeued;
    }
}