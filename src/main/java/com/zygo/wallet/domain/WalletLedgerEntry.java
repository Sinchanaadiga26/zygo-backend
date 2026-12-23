package com.zygo.wallet.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "wallet_ledger",
        indexes = {
                @Index(name = "idx_wallet_ledger_journal_id", columnList = "journal_id"),
                @Index(name = "idx_wallet_ledger_account_created", columnList = "account_id, created_at")
        }
)
@Getter
@Setter
public class WalletLedgerEntry {
    @Id
    private UUID id;

    @Column(name = "journal_id", nullable = false)
    private UUID journalId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "entry_type", nullable = false, length = 32)
    private String entryType;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "platform_fee_paise", nullable = false)
    private long platformFeePaise;

    @Column(name = "reference_type", nullable = false, length = 64)
    private String referenceType;

    @Column(name = "reference_id", nullable = false, length = 128)
    private String referenceId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 191)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}