package com.zygo.wallet.service;

import com.zygo.shared.exception.BusinessException;
import com.zygo.wallet.api.WalletFacade;
import com.zygo.wallet.domain.WalletAccount;
import com.zygo.wallet.domain.WalletLedgerEntry;
import com.zygo.wallet.repository.WalletAccountRepository;
import com.zygo.wallet.repository.WalletLedgerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class WalletService implements WalletFacade {
    private final WalletAccountRepository accountRepo;
    private final WalletLedgerRepository ledgerRepo;
    private final long minPayoutPaise;

    public WalletService(
            WalletAccountRepository accountRepo,
            WalletLedgerRepository ledgerRepo,
            @Value("${zygo.fare.min-payout-paise:10000}") long minPayoutPaise
    ) {
        this.accountRepo = accountRepo;
        this.ledgerRepo = ledgerRepo;
        this.minPayoutPaise = minPayoutPaise;
    }

    @Override
    @Transactional
    public void ensureAccount(UUID userId) {
        accountRepo.findById(userId).orElseGet(() -> {
            WalletAccount acc = new WalletAccount();
            acc.setUserId(userId);
            acc.setAvailablePaise(0);
            acc.setHeldPaise(0);
            return accountRepo.save(acc);
        });
    }

    @Override
    @Transactional
    public void creditTopup(UUID userId, long amountPaise, String referenceId, String idempotencyKey) {
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;
        ensureAccount(userId);
        WalletAccount acc = accountRepo.findById(userId).orElseThrow();
        acc.setAvailablePaise(acc.getAvailablePaise() + amountPaise);
        acc.setUpdatedAt(Instant.now());
        accountRepo.save(acc);
        appendLedger(userId, "TOPUP_CREDIT", amountPaise, 0, "PAYMENT", referenceId, idempotencyKey);
    }

    @Override
    @Transactional
    public void holdFare(UUID guestId, long amountPaise, String referenceId, String idempotencyKey) {
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;
        ensureAccount(guestId);
        WalletAccount acc = accountRepo.findById(guestId).orElseThrow();
        if (acc.getAvailablePaise() < amountPaise) {
            throw new BusinessException("INSUFFICIENT_WALLET", "Insufficient wallet balance to hold fare", HttpStatus.PAYMENT_REQUIRED);
        }
        acc.setAvailablePaise(acc.getAvailablePaise() - amountPaise);
        acc.setHeldPaise(acc.getHeldPaise() + amountPaise);
        acc.setUpdatedAt(Instant.now());
        accountRepo.save(acc);
        appendLedger(guestId, "HOLD", amountPaise, 0, "BOOKING", referenceId, idempotencyKey);
    }

    @Override
    @Transactional
    public void releaseFare(UUID guestId, long amountPaise, String referenceId, String idempotencyKey) {
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;
        ensureAccount(guestId);
        WalletAccount acc = accountRepo.findById(guestId).orElseThrow();
        long release = Math.min(acc.getHeldPaise(), amountPaise);
        acc.setHeldPaise(acc.getHeldPaise() - release);
        acc.setAvailablePaise(acc.getAvailablePaise() + release);
        acc.setUpdatedAt(Instant.now());
        accountRepo.save(acc);
        appendLedger(guestId, "RELEASE", release, 0, "BOOKING", referenceId, idempotencyKey);
    }

    @Override
    @Transactional
    public void settleRide(UUID guestId, UUID hostId, long farePaise, long platformFeePaise, String referenceId, String idempotencyKey) {
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;
        ensureAccount(guestId);
        ensureAccount(hostId);
        WalletAccount guest = accountRepo.findById(guestId).orElseThrow();
        WalletAccount host = accountRepo.findById(hostId).orElseThrow();

        long debit = Math.min(guest.getHeldPaise(), farePaise);
        guest.setHeldPaise(guest.getHeldPaise() - debit);
        guest.setUpdatedAt(Instant.now());
        accountRepo.save(guest);

        long hostCredit = Math.max(0, debit - platformFeePaise);
        host.setAvailablePaise(host.getAvailablePaise() + hostCredit);
        host.setUpdatedAt(Instant.now());
        accountRepo.save(host);

        appendLedger(guestId, "SETTLE_DEBIT", debit, platformFeePaise, "RIDE", referenceId, idempotencyKey + ":guest");
        appendLedger(hostId, "SETTLE_CREDIT", hostCredit, platformFeePaise, "RIDE", referenceId, idempotencyKey + ":host");
    }

    @Override
    @Transactional
    public void debitPayout(UUID hostId, long amountPaise, String upiId, String idempotencyKey) {
        if (amountPaise < minPayoutPaise) {
            throw new BusinessException("PAYOUT_BELOW_MIN", "Minimum payout is " + minPayoutPaise + " paise", HttpStatus.BAD_REQUEST);
        }
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;
        ensureAccount(hostId);
        WalletAccount host = accountRepo.findById(hostId).orElseThrow();
        if (host.getAvailablePaise() < amountPaise) {
            throw new BusinessException("INSUFFICIENT_BALANCE", "Insufficient available balance for payout", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        host.setAvailablePaise(host.getAvailablePaise() - amountPaise);
        host.setUpdatedAt(Instant.now());
        accountRepo.save(host);
        appendLedger(hostId, "PAYOUT_DEBIT", amountPaise, 0, "UPI_PAYOUT:" + upiId, hostId.toString(), idempotencyKey);
    }

    @Override
    @Transactional
    public void applyPenalty(UUID guestId, UUID hostId, long penaltyPaise, String referenceId, String idempotencyKey) {
        if (penaltyPaise <= 0 || ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;
        ensureAccount(guestId);
        ensureAccount(hostId);
        WalletAccount guest = accountRepo.findById(guestId).orElseThrow();
        WalletAccount host = accountRepo.findById(hostId).orElseThrow();

        long penalty = Math.min(guest.getHeldPaise(), penaltyPaise);
        long refund = Math.max(0, guest.getHeldPaise() - penalty);

        guest.setHeldPaise(0);
        guest.setAvailablePaise(guest.getAvailablePaise() + refund);
        guest.setUpdatedAt(Instant.now());
        accountRepo.save(guest);

        host.setAvailablePaise(host.getAvailablePaise() + penalty);
        host.setUpdatedAt(Instant.now());
        accountRepo.save(host);

        appendLedger(guestId, "PENALTY_DEBIT", penalty, 0, "BOOKING", referenceId, idempotencyKey + ":guest");
        if (refund > 0) {
            appendLedger(guestId, "RELEASE", refund, 0, "BOOKING", referenceId, idempotencyKey + ":refund");
        }
        appendLedger(hostId, "PENALTY_CREDIT", penalty, 0, "BOOKING", referenceId, idempotencyKey + ":host");
    }

    public WalletAccount getAccount(UUID userId) {
        ensureAccount(userId);
        return accountRepo.findById(userId).orElseThrow();
    }

    public List<WalletLedgerEntry> getLedger(UUID userId) {
        return ledgerRepo.findTop50ByAccountIdOrderByCreatedAtDesc(userId);
    }

    private void appendLedger(UUID accountId, String type, long amount, long fee, String refType, String refId, String idemKey) {
        WalletLedgerEntry e = new WalletLedgerEntry();
        e.setId(UUID.randomUUID());
        e.setAccountId(accountId);
        e.setEntryType(type);
        e.setAmountPaise(amount);
        e.setPlatformFeePaise(fee);
        e.setReferenceType(refType);
        e.setReferenceId(refId);
        e.setIdempotencyKey(idemKey);
        ledgerRepo.save(e);
    }
}
