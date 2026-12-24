package com.zygo.payout;

import com.zygo.wallet.WalletJournalQueryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PayoutReconciliationServiceTest {

    @Mock
    private PayoutRepository payoutRepository;

    @Mock
    private PayoutService payoutService;

    @Mock
    private WalletJournalQueryPort walletJournalQueryPort;

    @InjectMocks
    private PayoutReconciliationService service;

    @Test
    void skipsWhenJournalMissing() {
        UUID payoutId = UUID.randomUUID();
        UUID journalId = UUID.randomUUID();

        Payout payout = mock(Payout.class);
        when(payout.getId()).thenReturn(payoutId);
        when(payout.getStatus()).thenReturn(PayoutStatus.INITIATED);
        when(payout.getJournalId()).thenReturn(journalId);

        when(payoutRepository.findAll()).thenReturn(List.of(payout));
        when(walletJournalQueryPort.findJournalSummary(journalId)).thenReturn(Optional.empty());

        service.reconcilePendingPayouts();

        verify(payoutService, never()).markProcessing(any());
    }

    @Test
    void skipsWhenAmountDoesNotMatchLedger() {
        UUID payoutId = UUID.randomUUID();
        UUID journalId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        Payout payout = mock(Payout.class);
        when(payout.getId()).thenReturn(payoutId);
        when(payout.getStatus()).thenReturn(PayoutStatus.FAILED);
        when(payout.getJournalId()).thenReturn(journalId);
        when(payout.getAmountPaise()).thenReturn(5000L);

        WalletJournalQueryPort.JournalSummary summary =
                new WalletJournalQueryPort.JournalSummary(journalId, accountId, -4500L, 2);

        when(payoutRepository.findAll()).thenReturn(List.of(payout));
        when(walletJournalQueryPort.findJournalSummary(journalId)).thenReturn(Optional.of(summary));

        service.reconcilePendingPayouts();

        verify(payoutService, never()).markProcessing(any());
    }

    @Test
    void marksProcessingWhenLedgerMatchesAbsAmount() {
        UUID payoutId = UUID.randomUUID();
        UUID journalId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        Payout payout = mock(Payout.class);
        when(payout.getId()).thenReturn(payoutId);
        when(payout.getStatus()).thenReturn(PayoutStatus.INITIATED);
        when(payout.getJournalId()).thenReturn(journalId);
        when(payout.getAmountPaise()).thenReturn(5000L);

        WalletJournalQueryPort.JournalSummary summary =
                new WalletJournalQueryPort.JournalSummary(journalId, accountId, -5000L, 2);

        when(payoutRepository.findAll()).thenReturn(List.of(payout));
        when(walletJournalQueryPort.findJournalSummary(journalId)).thenReturn(Optional.of(summary));

        service.reconcilePendingPayouts();

        verify(payoutService).markProcessing(payoutId);
    }

    @Test
    void ignoresNonCandidateStatuses() {
        Payout settled = mock(Payout.class);
        when(settled.getStatus()).thenReturn(PayoutStatus.SETTLED);

        when(payoutRepository.findAll()).thenReturn(List.of(settled));

        service.reconcilePendingPayouts();

        verifyNoInteractions(walletJournalQueryPort, payoutService);
    }
}