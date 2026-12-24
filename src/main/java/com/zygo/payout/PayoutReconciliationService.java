package com.zygo.payout;
import com.zygo.wallet.WalletJournalQueryPort;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PayoutReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(PayoutReconciliationService.class);

    private final PayoutRepository payoutRepository;
    private final PayoutService payoutService;
    private final WalletJournalQueryPort walletJournalQueryPort;

    public PayoutReconciliationService(
            PayoutRepository payoutRepository,
            PayoutService payoutService,
            @Nullable WalletJournalQueryPort walletJournalQueryPort
    ) {
        this.payoutRepository = payoutRepository;
        this.payoutService = payoutService;
        this.walletJournalQueryPort = walletJournalQueryPort;
    }

    @Scheduled(fixedDelayString = "${app.payouts.reconcile-delay-ms:60000}")
    @Transactional
    public void reconcilePendingPayouts() {
        List<Payout> candidates = payoutRepository.findAll(); // Replace with your retry-queue query if already present
        for (Payout payout : candidates) {
            if (payout.getStatus() != PayoutStatus.INITIATED && payout.getStatus() != PayoutStatus.FAILED) {
                continue;
            }
            if (!matchesLedgerJournal(payout)) {
                continue;
            }
            payoutService.markProcessing(payout.getId());
        }
    }

    private boolean matchesLedgerJournal(Payout payout) {
        if (walletJournalQueryPort == null || payout.getJournalId() == null) {
            return true;
        }
        Optional<WalletJournalQueryPort.JournalSummary> summaryOpt =
                walletJournalQueryPort.findJournalSummary(payout.getJournalId());
        if (summaryOpt.isEmpty()) {
            log.warn("Skipping payout {} due to missing wallet journal {}", payout.getId(), payout.getJournalId());
            return false;
        }
        long ledgerAmount = Math.abs(summaryOpt.get().netAmountPaise());
        if (ledgerAmount != payout.getAmountPaise()) {
            log.warn(
                    "Skipping payout {} due to amount mismatch: payout={} paise, ledger={} paise",
                    payout.getId(),
                    payout.getAmountPaise(),
                    ledgerAmount
            );
            return false;
        }
        return true;
    }
}