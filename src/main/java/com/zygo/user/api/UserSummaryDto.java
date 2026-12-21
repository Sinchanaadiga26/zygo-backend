package com.zygo.user.api;

import java.util.UUID;

public record UserSummaryDto(
        UUID id,
        String fullName,
        String gender,
        boolean corpVerified,
        String corpEmail,
        int trustScore,
        double ratingAvg
) {}
