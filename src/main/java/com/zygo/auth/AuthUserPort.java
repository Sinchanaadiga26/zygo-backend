package com.zygo.auth;

import java.util.UUID;

public interface AuthUserPort {
    UUID findOrCreateUserIdByTarget(String normalizedTarget);
    int currentTokenVersion(UUID userId);
    void incrementTokenVersion(UUID userId);
}