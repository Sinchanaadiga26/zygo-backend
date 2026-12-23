package com.zygo.wallet;

import com.zygo.wallet.domain.WalletAccount;
import com.zygo.wallet.domain.WalletLedgerEntry;
import com.zygo.wallet.repository.WalletAccountRepository;
import com.zygo.wallet.repository.WalletLedgerRepository;
import com.zygo.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletAccountRepository accountRepo;

    @Mock
    private WalletLedgerRepository ledgerRepo;

    private WalletService walletService;

    @BeforeEach
    void setUp() {
        walletService = new WalletService(accountRepo, ledgerRepo, 10_000L);
    }

    @Test
    void settleRideSharesJournalIdAcrossGuestAndHostLegs() {
        UUID guestId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();

        WalletAccount guest = new WalletAccount();
        guest.setUserId(guestId);
        guest.setHeldPaise(50_000L);
        guest.setAvailablePaise(0L);

        WalletAccount host = new WalletAccount();
        host.setUserId(hostId);
        host.setHeldPaise(0L);
        host.setAvailablePaise(0L);

        when(accountRepo.existsById(guestId)).thenReturn(true);
        when(accountRepo.existsById(hostId)).thenReturn(true);
        when(accountRepo.findByIdForUpdate(guestId)).thenReturn(Optional.of(guest));
        when(accountRepo.findByIdForUpdate(hostId)).thenReturn(Optional.of(host));
        when(accountRepo.findById(guestId)).thenReturn(Optional.of(guest));
        when(accountRepo.findById(hostId)).thenReturn(Optional.of(host));
        when(ledgerRepo.existsByIdempotencyKey(any())).thenReturn(false);

        walletService.settleRide(guestId, hostId, 50_000L, 5_000L, "ride-1", "idem-settle-1");

        ArgumentCaptor<WalletLedgerEntry> captor = ArgumentCaptor.forClass(WalletLedgerEntry.class);
        verify(ledgerRepo, atLeast(2)).save(captor.capture());

        List<WalletLedgerEntry> saved = captor.getAllValues();
        assertEquals(2, saved.size());
        Set<UUID> journalIds = saved.stream()
                .map(WalletLedgerEntry::getJournalId)
                .collect(Collectors.toSet());
        assertEquals(1, journalIds.size());
        assertNotNull(journalIds.iterator().next());
    }

    @Test
    void applyPenaltySharesJournalIdAcrossPenaltyRefundAndCreditLegs() {
        UUID guestId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();

        WalletAccount guest = new WalletAccount();
        guest.setUserId(guestId);
        guest.setHeldPaise(50_000L);
        guest.setAvailablePaise(0L);

        WalletAccount host = new WalletAccount();
        host.setUserId(hostId);
        host.setHeldPaise(0L);
        host.setAvailablePaise(0L);

        when(accountRepo.existsById(guestId)).thenReturn(true);
        when(accountRepo.existsById(hostId)).thenReturn(true);
        when(accountRepo.findByIdForUpdate(guestId)).thenReturn(Optional.of(guest));
        when(accountRepo.findByIdForUpdate(hostId)).thenReturn(Optional.of(host));
        when(accountRepo.findById(guestId)).thenReturn(Optional.of(guest));
        when(accountRepo.findById(hostId)).thenReturn(Optional.of(host));
        when(ledgerRepo.existsByIdempotencyKey(any())).thenReturn(false);

        walletService.applyPenalty(guestId, hostId, 15_000L, "booking-1", "idem-pen-1");

        ArgumentCaptor<WalletLedgerEntry> captor = ArgumentCaptor.forClass(WalletLedgerEntry.class);
        verify(ledgerRepo, atLeast(3)).save(captor.capture());

        List<WalletLedgerEntry> saved = captor.getAllValues();
        assertEquals(3, saved.size());
        Set<UUID> journalIds = saved.stream()
                .map(WalletLedgerEntry::getJournalId)
                .collect(Collectors.toSet());
        assertEquals(1, journalIds.size());
        assertNotNull(journalIds.iterator().next());
    }
}