package com.zygo.wallet.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wallet_ledger")
@Getter
@Setter
public class WalletLedgerEntry {
    @Id
    private UUID id;
    private UUID accountId;
    private String entryType;
    private long amountPaise;
    private long platformFeePaise;
    private String referenceType;
    private String referenceId;
    private String idempotencyKey;
    private Instant createdAt = Instant.now();
}
