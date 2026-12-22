package com.example.staj1.controller;

import com.example.staj1.exception.GlobalExceptionHandler;
import com.example.staj1.service.EmailVerificationService;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EmailVerificationControllerTests {
    EmailVerificationService service; MockMvc mvc;

    @BeforeEach void setup() {
        service = mock(EmailVerificationService.class);
        mvc = MockMvcBuilders.standaloneSetup(new EmailVerificationController(service, new com.example.staj1.security.AuthRateLimiter()))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test void validLinkAnswersWithSuccessMessage() throws Exception {
        mvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("E-posta adresin doğrulandı. Artık giriş yapabilirsin."));
    }

    @Test void invalidLinkMessageIsReturned() throws Exception {
        doThrow(new com.example.staj1.exception.InvalidRequestException("geçersiz")).when(service).verify(any());
        mvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"x\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("geçersiz"));
    }

    @Test void emptyTokenFailsValidation() throws Exception {
        mvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test void resendAlwaysAnswersTheSame() throws Exception {
        mvc.perform(post("/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"yok@example.test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Bu adresle doğrulanmamış bir hesap varsa yeni doğrulama bağlantısı gönderildi."));
    }

    @Test void resendRejectsInvalidEmail() throws Exception {
        mvc.perform(post("/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"eposta-degil\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
