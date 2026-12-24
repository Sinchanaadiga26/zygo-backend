package com.zygo.auth;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public record OtpRequestDto(String target) {}
    public record OtpVerifyDto(String target, String code) {}
    public record RefreshDto(String refreshToken) {}
    public record LogoutAllDto(UUID userId) {}

    @PostMapping("/otp/request")
    public ResponseEntity<?> requestOtp(@RequestBody OtpRequestDto body) {
        authService.requestOtp(body.target());
        return ResponseEntity.accepted().body(Map.of("status", "otp_sent"));
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<AuthService.TokenPair> verifyOtp(@RequestBody OtpVerifyDto body) {
        return ResponseEntity.ok(authService.verifyOtp(body.target(), body.code()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthService.TokenPair> refresh(@RequestBody RefreshDto body) {
        return ResponseEntity.ok(authService.refresh(body.refreshToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshDto body) {
        authService.logout(body != null ? body.refreshToken() : null);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@RequestBody LogoutAllDto body) {
        authService.logoutAll(body.userId());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(AuthService.RateLimitedException.class)
    public ResponseEntity<?> handleRateLimit(AuthService.RateLimitedException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(AuthService.AuthException.class)
    public ResponseEntity<?> handleAuthError(AuthService.AuthException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", ex.getMessage()));
    }
}