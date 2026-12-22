package com.example.staj1.controller;

import com.example.staj1.Dto.ForgotPasswordRequest;
import com.example.staj1.Dto.ResetPasswordRequest;
import com.example.staj1.security.AuthRateLimiter;
import com.example.staj1.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final AuthRateLimiter rateLimiter;

    public PasswordResetController(PasswordResetService passwordResetService, AuthRateLimiter rateLimiter) {
        this.passwordResetService = passwordResetService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/forgot-password")
    public Map<String, String> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
                                              HttpServletRequest http) {
        rateLimiter.mailRequest(http.getRemoteAddr());
        passwordResetService.requestReset(request);
        return Map.of("message", "Bu e-posta adresiyle kayıtlı bir hesap varsa şifre sıfırlama bağlantısı gönderildi.");
    }

    @PostMapping("/reset-password")
    public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return Map.of("message", "Şifren değiştirildi. Yeni şifrenle giriş yapabilirsin.");
    }
}
