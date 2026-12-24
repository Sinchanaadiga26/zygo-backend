package com.zygo.payout.web;

import com.zygo.payout.Payout;
import com.zygo.payout.PayoutRepository;
import com.zygo.payout.PayoutService;
import com.zygo.payout.PayoutStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payouts/webhooks")
public class PayoutWebhookController {

    private final PayoutRepository payoutRepository;
    private final PayoutService payoutService;

    public PayoutWebhookController(PayoutRepository payoutRepository, PayoutService payoutService) {
        this.payoutRepository = payoutRepository;
        this.payoutService = payoutService;
    }

    public record PayoutWebhookEvent(
        @NotNull UUID payoutId,
        @NotBlank String providerReference,
        @NotBlank String eventStatus, // SETTLED | FAILED
        String failureReason
    ) {}

    @PostMapping
    public ResponseEntity<Void> handleWebhook(@RequestBody PayoutWebhookEvent event) {
        Payout payout = payoutRepository.findById(event.payoutId()).orElse(null);
        if (payout == null) {
            return ResponseEntity.notFound().build();
        }
        if (payout.getStatus() == PayoutStatus.SETTLED || payout.getStatus() == PayoutStatus.REVERSED) {
            return ResponseEntity.ok().build(); // idempotent replay
        }

        if ("SETTLED".equalsIgnoreCase(event.eventStatus())) {
            if (payout.getStatus() == PayoutStatus.INITIATED) {
                payoutService.markProcessing(payout.getId());
            }
            payoutService.markSettled(payout.getId(), event.providerReference());
        } else if ("FAILED".equalsIgnoreCase(event.eventStatus())) {
            if (payout.getStatus() == PayoutStatus.INITIATED) {
                payoutService.markProcessing(payout.getId());
            }
            payoutService.markFailed(
                payout.getId(),
                event.failureReason() != null ? event.failureReason() : "provider_failed",
                Duration.ofMinutes(5)
            );
        }
        return ResponseEntity.ok().build();
    }
}