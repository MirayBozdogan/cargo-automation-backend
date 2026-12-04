package com.example.staj1.controller;

import com.example.staj1.Dto.ResendVerificationRequest;
import com.example.staj1.Dto.VerifyEmailRequest;
import com.example.staj1.service.EmailVerificationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    public EmailVerificationController(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    @PostMapping("/verify-email")
    public Map<String, String> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        emailVerificationService.verify(request);
        return Map.of("message", "E-posta adresin doğrulandı. Artık giriş yapabilirsin.");
    }

    @PostMapping("/resend-verification")
    public Map<String, String> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
        emailVerificationService.resend(request);
        return Map.of("message", "Bu adresle doğrulanmamış bir hesap varsa yeni doğrulama bağlantısı gönderildi.");
    }
}
