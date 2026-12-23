package com.zygo.payout;

import java.util.EnumSet;
import java.util.Set;

public enum PayoutStatus {
    INITIATED,
    PROCESSING,
    SETTLED,
    FAILED,
    REVERSED;

    public boolean canTransitionTo(PayoutStatus target) {
        return switch (this) {
            case INITIATED -> target == PROCESSING;
            case PROCESSING -> target == SETTLED || target == FAILED;
            case FAILED -> target == PROCESSING || target == REVERSED;
            case SETTLED -> target == REVERSED;
            case REVERSED -> false;
        };
    }
}