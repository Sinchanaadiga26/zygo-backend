package com.zygo.user.api;

import java.util.UUID;

public interface UserFacade {
    // Authentication is phone-based. This maps an OTP-authenticated phone
    // number to the application's stable UUID identity.
    UUID findOrCreateUserByPhone(String phone);
    String getPhoneByUserId(UUID userId);
    UserSummaryDto getUserSummary(UUID userId);
    void adjustTrustScore(UUID userId, int delta);
}
