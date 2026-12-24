package com.zygo.auth;

public interface OtpSender {
    void sendOtp(String normalizedTarget, String otpCode);
}