package com.zygo.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    /*
     * OncePerRequestFilter is a servlet filter, so this class is not tied to
     * one controller. It runs before Spring MVC dispatches the request.
     *
     * Webhook endpoints authenticate with their own signatures instead of a
     * bearer access token, so JWT processing is skipped for those routes.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/api/v1/webhooks/razorpay")
                || path.startsWith("/api/v1/webhooks/")
                || path.startsWith("/api/v1/wallet/webhooks/");
    }

    /*
     * Protected-request authentication flow:
     *
     * 1. The client sends:
     *      Authorization: Bearer <accessToken>
     *
     * 2. This method extracts only the text after "Bearer ".
     *
     * 3. JwtService verifies the token and converts its subject plus claims
     *    into a small CurrentUser object.
     *
     * 4. UsernamePasswordAuthenticationToken is the Spring Security object
     *    representing an authenticated principal.
     *
     * 5. SecurityContextHolder makes CurrentUser available to controllers
     *    through @AuthenticationPrincipal.
     *
     * Invalid or absent tokens do not throw here. The filter clears any old
     * security context and continues. SecurityConfig will then return 401 for
     * routes that require authentication.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                CurrentUser user = jwtService.parseAndValidate(header.substring(7));
                var auth = new UsernamePasswordAuthenticationToken(user, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}