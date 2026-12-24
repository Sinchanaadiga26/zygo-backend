package com.zygo.wallet;

import java.util.Optional;
import java.util.UUID;

public interface WalletJournalQueryPort {
    Optional<JournalSummary> findJournalSummary(UUID journalId);

    record JournalSummary(
            UUID journalId,
            UUID accountId,
            long netAmountPaise,
            int entryCount
    ) {}
}