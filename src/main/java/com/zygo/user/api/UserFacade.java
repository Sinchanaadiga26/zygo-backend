package com.zygo.user.api;

import java.util.UUID;

public interface UserFacade {
    UUID findOrCreateUserByPhone(String phone);
    String getPhoneByUserId(UUID userId);
    UserSummaryDto getUserSummary(UUID userId);
    void adjustTrustScore(UUID userId, int delta);
}
