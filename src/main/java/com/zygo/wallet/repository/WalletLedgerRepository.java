package com.zygo.wallet.repository;

import com.zygo.wallet.domain.WalletLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface WalletLedgerRepository extends JpaRepository<WalletLedgerEntry, UUID> {
    boolean existsByIdempotencyKey(String idempotencyKey);
    List<WalletLedgerEntry> findTop50ByAccountIdOrderByCreatedAtDesc(UUID accountId);
}
