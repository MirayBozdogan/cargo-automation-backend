package com.example.staj1.Dto;

import com.example.staj1.model.EmailAddress;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public class ResendVerificationRequest {

    @NotBlank(message = "E-posta alanı boş bırakılamaz.")
    @Email(message = "Geçerli bir e-posta adresi giriniz.")
    private String email;

    public ResendVerificationRequest() {
    }

    public ResendVerificationRequest(String email) {
        this.email = EmailAddress.normalize(email);
    }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = EmailAddress.normalize(email); }
}
