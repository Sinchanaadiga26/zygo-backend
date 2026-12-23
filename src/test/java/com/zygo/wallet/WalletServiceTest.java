package com.zygo.wallet;

import com.zygo.shared.exception.BusinessException;
import com.zygo.wallet.domain.WalletAccount;
import com.zygo.wallet.domain.WalletLedgerEntry;
import com.zygo.wallet.repository.WalletAccountRepository;
import com.zygo.wallet.repository.WalletLedgerRepository;
import com.zygo.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock private WalletAccountRepository accountRepo;
    @Mock private WalletLedgerRepository ledgerRepo;

    private WalletService service;
    private ConcurrentHashMap<UUID, WalletAccount> accounts;
    private ConcurrentHashMap<String, WalletLedgerEntry> ledgerByKey;

    @BeforeEach
    void setUp() {
        service = new WalletService(accountRepo, ledgerRepo, 10000L);
        accounts = new ConcurrentHashMap<>();
        ledgerByKey = new ConcurrentHashMap<>();

        lenient().when(accountRepo.existsById(any(UUID.class)))
                .thenAnswer(inv -> accounts.containsKey(inv.getArgument(0)));
        lenient().when(accountRepo.insertIfAbsent(any(UUID.class), any(Instant.class)))
                .thenAnswer(inv -> {
                    UUID userId = inv.getArgument(0);
                    Instant updatedAt = inv.getArgument(1);
                    WalletAccount created = accounts.computeIfAbsent(userId, id -> {
                        WalletAccount acc = new WalletAccount();
                        acc.setUserId(id);
                        acc.setAvailablePaise(0);
                        acc.setHeldPaise(0);
                        acc.setUpdatedAt(updatedAt);
                        return acc;
                    });
                    return created != null ? 1 : 0;
                });
        lenient().when(accountRepo.findById(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(accounts.get(inv.getArgument(0))));
        lenient().when(accountRepo.findByIdForUpdate(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(accounts.get(inv.getArgument(0))));
        lenient().when(accountRepo.save(any(WalletAccount.class))).thenAnswer(inv -> {
            WalletAccount acc = inv.getArgument(0);
            accounts.put(acc.getUserId(), acc);
            return acc;
        });
        lenient().when(accountRepo.saveAndFlush(any(WalletAccount.class))).thenAnswer(inv -> {
            WalletAccount acc = inv.getArgument(0);
            accounts.put(acc.getUserId(), acc);
            return acc;
        });

        lenient().when(ledgerRepo.existsByIdempotencyKey(anyString()))
                .thenAnswer(inv -> ledgerByKey.containsKey(inv.getArgument(0)));
        lenient().when(ledgerRepo.save(any(WalletLedgerEntry.class))).thenAnswer(inv -> {
            WalletLedgerEntry entry = inv.getArgument(0);
            ledgerByKey.put(entry.getIdempotencyKey(), entry);
            return entry;
        });
    }

    @Test
    void creditTopupIsIdempotent() {
        UUID userId = UUID.randomUUID();
        service.creditTopup(userId, 50000, "pay-1", "topup:1");
        service.creditTopup(userId, 50000, "pay-1", "topup:1");

        assertEquals(50000, accounts.get(userId).getAvailablePaise());
        assertEquals(1, ledgerByKey.size());
    }

    @Test
    void holdFareThrowsWhenInsufficientBalance() {
        UUID guestId = UUID.randomUUID();
        service.creditTopup(guestId, 2000, "pay-2", "topup:2");

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> service.holdFare(guestId, 5000, "book-1", "hold:1")
        );
        assertEquals(402, ex.getStatus().value());
    }

    @Test
    void debitPayoutChecksMinAndBalance() {
        UUID hostId = UUID.randomUUID();
        service.creditTopup(hostId, 15000, "pay-3", "topup:3");

        BusinessException belowMin = assertThrows(
                BusinessException.class,
                () -> service.debitPayout(hostId, 5000, "host@upi", "payout:1")
        );
        assertEquals(400, belowMin.getStatus().value());

        BusinessException insufficient = assertThrows(
                BusinessException.class,
                () -> service.debitPayout(hostId, 20000, "host@upi", "payout:2")
        );
        assertEquals(422, insufficient.getStatus().value());

        service.debitPayout(hostId, 12000, "host@upi", "payout:3");
        assertEquals(3000, accounts.get(hostId).getAvailablePaise());
    }

    @Test
    void settleRideTransfersHeldToHost() {
        UUID guestId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        service.creditTopup(guestId, 30000, "pay-4", "topup:4");
        service.holdFare(guestId, 20000, "book-2", "hold:2");

        service.settleRide(guestId, hostId, 20000, 2000, "ride-1", "settle:1");

        assertEquals(10000, accounts.get(guestId).getAvailablePaise());
        assertEquals(0, accounts.get(guestId).getHeldPaise());
        assertEquals(18000, accounts.get(hostId).getAvailablePaise());
    }

    @Test
    void applyPenaltySplitsHeldAndRefundsRemainder() {
        UUID guestId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        service.creditTopup(guestId, 20000, "pay-5", "topup:5");
        service.holdFare(guestId, 10000, "book-3", "hold:3");

        service.applyPenalty(guestId, hostId, 2500, "book-3", "penalty:1");

        assertEquals(17500, accounts.get(guestId).getAvailablePaise());
        assertEquals(0, accounts.get(guestId).getHeldPaise());
        assertEquals(2500, accounts.get(hostId).getAvailablePaise());
    }
}