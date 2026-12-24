package com.zygo.payout;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnMissingBean(PayoutProvider.class)
public class NoopPayoutProvider implements PayoutProvider {
    @Override
    public ProviderDispatchResult dispatch(UUID payoutId, UUID hostAccountId, long amountPaise, String idempotencyKey) {
        return new ProviderDispatchResult(true, "stub-" + payoutId, null);
    }
}