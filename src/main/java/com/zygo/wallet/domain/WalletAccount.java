package com.zygo.wallet.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wallet_accounts")
@Getter
@Setter
public class WalletAccount {
    @Id
    private UUID userId;
    private long availablePaise;
    private long heldPaise;
    @Version
    private long version;
    private Instant updatedAt = Instant.now();
}
