package com.zygo.auth.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class Msg91OtpClient {
    private static final Logger log = LoggerFactory.getLogger(Msg91OtpClient.class);

    private final HttpClient httpClient;
    private final String authKey;
    private final String templateId;
    private final boolean enabled;

    public Msg91OtpClient(
            @Value("${zygo.otp.msg91.auth-key:}") String authKey,
            @Value("${zygo.otp.msg91.template-id:}") String templateId,
            @Value("${zygo.otp.msg91.enabled:false}") boolean enabled
    ) {
        // A dedicated HTTP client keeps provider calls bounded through
        // connection and request timeouts.
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.authKey = authKey;
        this.templateId = templateId;
        this.enabled = enabled;
    }

    public void sendOtp(String phoneE164, String otp) {
        /*
         * Development mode:
         *
         * When MSG91 is disabled or its credentials are incomplete, the OTP is
         * logged instead of sent to an external provider. AuthService still
         * stores and validates the OTP normally. This mode must not be enabled
         * in a public or production deployment.
         */
        if (!enabled || authKey == null || authKey.isBlank() || templateId == null || templateId.isBlank()) {
            log.info("[DEV OTP] phone={} otp={}", phoneE164, otp);
            return;
        }

        // MSG91 receives digits only while Redis and PostgreSQL continue to use
        // the normalized application phone representation.
        String digitsOnly = phoneE164.replaceAll("[^0-9]", "");
        String body = String.format("{\"template_id\":\"%s\",\"mobile\":\"%s\",\"otp\":\"%s\"}",
                templateId, digitsOnly, otp);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://control.msg91.com/api/v5/otp"))
                .timeout(Duration.ofSeconds(10))
                .header("authkey", authKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("MSG91 OTP send failed with status {}: {}", response.statusCode(), response.body());
                throw new IllegalStateException("Failed to dispatch OTP via MSG91");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while dispatching OTP", e);
        } catch (Exception e) {
            throw new IllegalStateException("MSG91 OTP dispatch error", e);
        }
    }
}