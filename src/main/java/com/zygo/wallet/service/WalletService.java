package com.zygo.wallet.service;

import com.zygo.shared.exception.BusinessException;
import com.zygo.wallet.api.WalletFacade;
import com.zygo.wallet.domain.WalletAccount;
import com.zygo.wallet.domain.WalletLedgerEntry;
import com.zygo.wallet.repository.WalletAccountRepository;
import com.zygo.wallet.repository.WalletLedgerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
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
        if (accountRepo.existsById(userId)) {
            return;
        }
        accountRepo.insertIfAbsent(userId, Instant.now());
    }

    @Override
    @Transactional
    public void creditTopup(UUID userId, long amountPaise, String referenceId, String idempotencyKey) {
        validateKeyAndAmount(idempotencyKey, amountPaise);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        ensureAccount(userId);
        WalletAccount acc = lockAccount(userId);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        acc.setAvailablePaise(acc.getAvailablePaise() + amountPaise);
        acc.setUpdatedAt(Instant.now());
        accountRepo.save(acc);

        UUID journalId = UUID.randomUUID();
        appendLedgerIdempotent(journalId, userId, "TOPUP_CREDIT", amountPaise, 0, "PAYMENT", referenceId, idempotencyKey);
    }

    @Override
    @Transactional
    public void holdFare(UUID guestId, long amountPaise, String referenceId, String idempotencyKey) {
        validateKeyAndAmount(idempotencyKey, amountPaise);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        ensureAccount(guestId);
        WalletAccount acc = lockAccount(guestId);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        if (acc.getAvailablePaise() < amountPaise) {
            throw new BusinessException("INSUFFICIENT_WALLET", "Insufficient wallet balance to hold fare", HttpStatus.PAYMENT_REQUIRED);
        }
        acc.setAvailablePaise(acc.getAvailablePaise() - amountPaise);
        acc.setHeldPaise(acc.getHeldPaise() + amountPaise);
        acc.setUpdatedAt(Instant.now());
        accountRepo.save(acc);

        UUID journalId = UUID.randomUUID();
        appendLedgerIdempotent(journalId, guestId, "HOLD", amountPaise, 0, "BOOKING", referenceId, idempotencyKey);
    }

    @Override
    @Transactional
    public void releaseFare(UUID guestId, long amountPaise, String referenceId, String idempotencyKey) {
        validateKeyAndAmount(idempotencyKey, amountPaise);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        ensureAccount(guestId);
        WalletAccount acc = lockAccount(guestId);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        long release = Math.min(acc.getHeldPaise(), amountPaise);
        acc.setHeldPaise(acc.getHeldPaise() - release);
        acc.setAvailablePaise(acc.getAvailablePaise() + release);
        acc.setUpdatedAt(Instant.now());
        accountRepo.save(acc);

        UUID journalId = UUID.randomUUID();
        appendLedgerIdempotent(journalId, guestId, "RELEASE", release, 0, "BOOKING", referenceId, idempotencyKey);
    }

    @Override
    @Transactional
    public void settleRide(UUID guestId, UUID hostId, long farePaise, long platformFeePaise, String referenceId, String idempotencyKey) {
        validateKey(idempotencyKey);
        if (farePaise <= 0 || platformFeePaise < 0 || platformFeePaise > farePaise) {
            throw new BusinessException("INVALID_SETTLEMENT", "Invalid fare or platform fee amount", HttpStatus.BAD_REQUEST);
        }
        String guestKey = idempotencyKey + ":guest";
        String hostKey = idempotencyKey + ":host";
        if (ledgerRepo.existsByIdempotencyKey(guestKey) && ledgerRepo.existsByIdempotencyKey(hostKey)) return;

        ensureAccount(guestId);
        ensureAccount(hostId);
        WalletAccount[] pair = lockPair(guestId, hostId);
        WalletAccount guest = pair[0];
        WalletAccount host = pair[1];

        if (ledgerRepo.existsByIdempotencyKey(guestKey) && ledgerRepo.existsByIdempotencyKey(hostKey)) return;

        if (guest.getHeldPaise() < farePaise) {
            throw new BusinessException(
                    "HOLD_MISMATCH",
                    "Held balance (" + guest.getHeldPaise() + ") is less than settlement fare (" + farePaise + ")",
                    HttpStatus.CONFLICT
            );
        }

        guest.setHeldPaise(guest.getHeldPaise() - farePaise);
        guest.setUpdatedAt(Instant.now());
        accountRepo.save(guest);

        long hostCredit = farePaise - platformFeePaise;
        host.setAvailablePaise(host.getAvailablePaise() + hostCredit);
        host.setUpdatedAt(Instant.now());
        accountRepo.save(host);

        UUID journalId = UUID.randomUUID();
        appendLedgerIdempotent(journalId, guestId, "SETTLE_DEBIT", farePaise, platformFeePaise, "RIDE", referenceId, guestKey);
        appendLedgerIdempotent(journalId, hostId, "SETTLE_CREDIT", hostCredit, platformFeePaise, "RIDE", referenceId, hostKey);
    }

    @Override
    @Transactional
    public void debitPayout(UUID hostId, long amountPaise, String upiId, String idempotencyKey) {
        validateKey(idempotencyKey);
        if (amountPaise < minPayoutPaise) {
            throw new BusinessException("PAYOUT_BELOW_MIN", "Minimum payout is " + minPayoutPaise + " paise", HttpStatus.BAD_REQUEST);
        }
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        ensureAccount(hostId);
        WalletAccount host = lockAccount(hostId);
        if (ledgerRepo.existsByIdempotencyKey(idempotencyKey)) return;

        if (host.getAvailablePaise() < amountPaise) {
            throw new BusinessException("INSUFFICIENT_BALANCE", "Insufficient available balance for payout", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        host.setAvailablePaise(host.getAvailablePaise() - amountPaise);
        host.setUpdatedAt(Instant.now());
        accountRepo.save(host);

        UUID journalId = UUID.randomUUID();
        appendLedgerIdempotent(journalId, hostId, "PAYOUT_DEBIT", amountPaise, 0, "UPI_PAYOUT:" + upiId, hostId.toString(), idempotencyKey);
    }

    @Override
    @Transactional
    public void applyPenalty(UUID guestId, UUID hostId, long penaltyPaise, String referenceId, String idempotencyKey) {
        validateKey(idempotencyKey);
        if (penaltyPaise <= 0) return;

        String guestKey = idempotencyKey + ":guest";
        String hostKey = idempotencyKey + ":host";
        if (ledgerRepo.existsByIdempotencyKey(guestKey) && ledgerRepo.existsByIdempotencyKey(hostKey)) return;

        ensureAccount(guestId);
        ensureAccount(hostId);
        WalletAccount[] pair = lockPair(guestId, hostId);
        WalletAccount guest = pair[0];
        WalletAccount host = pair[1];

        if (ledgerRepo.existsByIdempotencyKey(guestKey) && ledgerRepo.existsByIdempotencyKey(hostKey)) return;

        long penalty = Math.min(guest.getHeldPaise(), penaltyPaise);
        long refund = Math.max(0, guest.getHeldPaise() - penalty);

        guest.setHeldPaise(0);
        guest.setAvailablePaise(guest.getAvailablePaise() + refund);
        guest.setUpdatedAt(Instant.now());
        accountRepo.save(guest);

        host.setAvailablePaise(host.getAvailablePaise() + penalty);
        host.setUpdatedAt(Instant.now());
        accountRepo.save(host);

        UUID journalId = UUID.randomUUID();
        appendLedgerIdempotent(journalId, guestId, "PENALTY_DEBIT", penalty, 0, "BOOKING", referenceId, guestKey);
        if (refund > 0) {
            appendLedgerIdempotent(journalId, guestId, "RELEASE", refund, 0, "BOOKING", referenceId, idempotencyKey + ":refund");
        }
        appendLedgerIdempotent(journalId, hostId, "PENALTY_CREDIT", penalty, 0, "BOOKING", referenceId, hostKey);
    }

    public WalletAccount getAccount(UUID userId) {
        ensureAccount(userId);
        return accountRepo.findById(userId).orElseThrow();
    }

    public List<WalletLedgerEntry> getLedger(UUID userId) {
        return ledgerRepo.findTop50ByAccountIdOrderByCreatedAtDesc(userId);
    }

    private WalletAccount lockAccount(UUID userId) {
        return accountRepo.findByIdForUpdate(userId)
                .orElseGet(() -> accountRepo.findById(userId).orElseThrow());
    }

    private WalletAccount[] lockPair(UUID guestId, UUID hostId) {
        UUID first = guestId.compareTo(hostId) <= 0 ? guestId : hostId;
        UUID second = first.equals(guestId) ? hostId : guestId;
        lockAccount(first);
        if (!first.equals(second)) {
            lockAccount(second);
        }
        return new WalletAccount[]{
                accountRepo.findById(guestId).orElseThrow(),
                accountRepo.findById(hostId).orElseThrow()
        };
    }

    private void appendLedgerIdempotent(
            UUID journalId,
            UUID accountId,
            String type,
            long amount,
            long fee,
            String refType,
            String refId,
            String idemKey
    ) {
        try {
            appendLedger(journalId, accountId, type, amount, fee, refType, refId, idemKey);
            ledgerRepo.flush();
        } catch (DataIntegrityViolationException ex) {
            if (!ledgerRepo.existsByIdempotencyKey(idemKey)) {
                throw ex;
            }
        }
    }

    private void appendLedger(
            UUID journalId,
            UUID accountId,
            String type,
            long amount,
            long fee,
            String refType,
            String refId,
            String idemKey
    ) {
        WalletLedgerEntry e = new WalletLedgerEntry();
        e.setId(UUID.randomUUID());
        e.setJournalId(journalId);
        e.setAccountId(accountId);
        e.setEntryType(type);
        e.setAmountPaise(amount);
        e.setPlatformFeePaise(fee);
        e.setReferenceType(refType);
        e.setReferenceId(refId);
        e.setIdempotencyKey(idemKey);
        ledgerRepo.save(e);
    }

    private void validateKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("MISSING_HEADER", "Idempotency-Key is required", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateKeyAndAmount(String idempotencyKey, long amountPaise) {
        validateKey(idempotencyKey);
        if (amountPaise <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "Amount must be greater than 0", HttpStatus.BAD_REQUEST);
        }
    }
}