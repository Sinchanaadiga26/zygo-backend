package com.zygo.shared.security;

import java.util.UUID;

public record CurrentUser(UUID userId, String phone) {}
