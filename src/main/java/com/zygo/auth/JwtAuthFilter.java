package com.zygo.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final SecretKey signingKey;
    private final ObjectProvider<AuthUserPort> authUserPortProvider;

    public JwtAuthFilter(
            @Value("${zygo.security.jwt-secret:}") String jwtSecret,
            ObjectProvider<AuthUserPort> authUserPortProvider
    ) {
        byte[] bytes = (jwtSecret != null ? jwtSecret : "").getBytes(StandardCharsets.UTF_8);
        this.signingKey = bytes.length >= 32 ? Keys.hmacShaKeyFor(bytes) : null;
        this.authUserPortProvider = authUserPortProvider;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            if (signingKey == null) {
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "JWT secret not configured");
                return;
            }
            AuthUserPort authUserPort = authUserPortProvider.getIfAvailable();
            if (authUserPort == null) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "AuthUserPort unavailable");
                return;
            }
            String token = header.substring(7).trim();
            try {
                Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

                UUID userId = UUID.fromString(claims.getSubject());
                Number verClaim = claims.get("ver", Number.class);
                if (verClaim == null || verClaim.intValue() != authUserPort.currentTokenVersion(userId)) {
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Token revoked");
                    return;
                }

                var auth = new UsernamePasswordAuthenticationToken(userId, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtException | IllegalArgumentException ex) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid token");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}