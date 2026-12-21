package com.zygo.wallet.web;

import com.zygo.shared.exception.BusinessException;
import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import com.zygo.wallet.domain.WalletAccount;
import com.zygo.wallet.domain.WalletLedgerEntry;
import com.zygo.wallet.infrastructure.RazorpaySignatureVerifier;
import com.zygo.wallet.service.WalletService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {
    private final WalletService walletService;
    private final RazorpaySignatureVerifier verifier;

    public WalletController(WalletService walletService, RazorpaySignatureVerifier verifier) {
        this.walletService = walletService;
        this.verifier = verifier;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> wallet(@AuthenticationPrincipal CurrentUser current) {
        WalletAccount acc = walletService.getAccount(current.userId());
        List<WalletLedgerEntry> entries = walletService.getLedger(current.userId());
        return ApiResponse.ok(Map.of("account", acc, "ledger", entries));
    }

    public record TopupOrderReq(long amountPaise) {}

    @PostMapping("/topup/order")
    public ApiResponse<Map<String, Object>> createOrder(@AuthenticationPrincipal CurrentUser current, @RequestBody TopupOrderReq req) {
        String orderId = "order_" + UUID.randomUUID().toString().substring(0, 8);
        return ApiResponse.ok(Map.of("orderId", orderId, "amountPaise", req.amountPaise(), "currency", "INR", "userId", current.userId()));
    }

    public record PaymentWebhookReq(UUID userId, long amountPaise, String paymentId) {}

    @PostMapping("/webhooks/payment")
    public ApiResponse<String> webhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody String rawPayload
    ) {
        if (!verifier.verify(rawPayload, signature)) {
            throw new BusinessException("INVALID_SIGNATURE", "Invalid Razorpay webhook signature", HttpStatus.UNAUTHORIZED);
        }
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            PaymentWebhookReq req = mapper.readValue(rawPayload, PaymentWebhookReq.class);
            walletService.creditTopup(req.userId(), req.amountPaise(), req.paymentId(), "rzp:" + req.paymentId());
            return ApiResponse.ok("CREDITED");
        } catch (Exception e) {
            throw new BusinessException("BAD_WEBHOOK", "Malformed webhook payload", HttpStatus.BAD_REQUEST);
        }
    }

    public record PayoutReq(long amountPaise, String upiId) {}

    @PostMapping("/payout")
    public ApiResponse<Map<String, Object>> payout(
            @AuthenticationPrincipal CurrentUser current,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody PayoutReq req
    ) {
        walletService.debitPayout(current.userId(), req.amountPaise(), req.upiId(), "payout:" + idempotencyKey);
        return ApiResponse.ok(Map.of("status", "INITIATED", "upiId", req.upiId(), "amountPaise", req.amountPaise()));
    }
}
