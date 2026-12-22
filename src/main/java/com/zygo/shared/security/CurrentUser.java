package com.zygo.shared.security;

import java.util.UUID;

/*
 * The authenticated-principal object installed in Spring Security.
 *
 * JwtAuthenticationFilter creates this record after successfully validating
 * the access JWT. Controllers receive it through @AuthenticationPrincipal
 * and use userId() for ownership checks and database operations.
 *
 * This object is request-scoped in practice: it is built from the JWT and is
 * not an HTTP session or a JPA entity.
 */
public record CurrentUser(UUID userId, String phone) {}
