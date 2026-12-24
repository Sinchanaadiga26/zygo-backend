package com.zygo.payout;

import java.util.UUID;

public interface PayoutProvider {
    ProviderDispatchResult dispatch(UUID payoutId, UUID hostAccountId, long amountPaise, String idempotencyKey);

    record ProviderDispatchResult(boolean accepted, String providerReference, String failureReason) {}
}