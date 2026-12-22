package com.zygo.auth.web;

import com.zygo.auth.service.AuthService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    /*
     * Public OTP endpoints start the authentication process. There is no JWT
     * during the send or verify stage. A JWT is issued only after a valid OTP
     * has been accepted.
     *
     * Complete client flow:
     *
     * POST /send-otp
     *   -> Redis stores a hashed OTP.
     *
     * POST /verify-otp
     *   -> Verify OTP.
     *   -> Receive accessToken and refreshToken.
     *
     * Protected request
     *   -> Send accessToken in Authorization: Bearer <accessToken>.
     *
     * POST /refresh
     *   -> Send refreshToken.
     *   -> Receive a new accessToken and replacement refreshToken.
     *
     * POST /logout
     *   -> Revoke the supplied refreshToken.
     */

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public record SendOtpRequest(String phone) {}
    public record VerifyOtpRequest(String phone, String otp) {}
    public record RefreshRequest(String refreshToken) {}
    public record LogoutRequest(String refreshToken) {}

    /*
     * Entry point for OTP delivery. This endpoint is public because the user
     * cannot have an access token yet. It forwards the phone to AuthService,
     * which normalizes it, applies cooldown and creates the OTP.
     */
    @PostMapping("/send-otp")
    public ResponseEntity<Void> sendOtp(@RequestBody SendOtpRequest req) {
        authService.sendOtp(req.phone());
        return ResponseEntity.ok().build();
    }

    /*
     * Verifies the OTP and creates the login session. The response contains
     * accessToken and refreshToken, which the client uses for the next
     * authentication steps.
     */
    @PostMapping("/verify-otp")
    public ResponseEntity<Map<String, Object>> verifyOtp(@RequestBody VerifyOtpRequest req) {
        return ResponseEntity.ok(authService.verifyOtp(req.phone(), req.otp()));
    }

    /*
     * Refreshes an existing login without repeating OTP verification. The raw
     * refresh token is the credential; it is not used as a bearer access token.
     */
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@RequestBody RefreshRequest req) {
        return ResponseEntity.ok(authService.refresh(req.refreshToken()));
    }

    /*
     * Revokes a refresh token. The caller remains stateless until an existing
     * access token expires unless the access-token allowlist is separately
     * implemented.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody LogoutRequest req) {
        authService.logout(req.refreshToken());
        return ResponseEntity.ok().build();
    }
}