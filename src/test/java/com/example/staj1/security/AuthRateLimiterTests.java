package com.example.staj1.security;

import com.example.staj1.Dto.LoginRequest;
import com.example.staj1.controller.AuthController;
import com.example.staj1.exception.GlobalExceptionHandler;
import com.example.staj1.exception.GlobalExceptionHandler.EmailNotVerifiedException;
import com.example.staj1.security.AuthRateLimiter.TooManyAttemptsException;
import com.example.staj1.service.AuthService;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthRateLimiterTests {
    static final String IP = "203.0.113.5", EMAIL = "ali@example.test";
    Instant now = Instant.parse("2026-12-22T10:00:00Z");
    AuthRateLimiter limiter = new AuthRateLimiter(new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    });

    void attempts(int count) { for (int i = 0; i < count; i++) limiter.loginAttempt(IP, EMAIL); }
    void blocked(Executable2 action) { assertThrows(TooManyAttemptsException.class, action::run); }
    interface Executable2 { void run(); }

    @Test void sixthAttemptIsBlockedUntilTheWindowEnds() {
        attempts(5);
        var error = assertThrows(TooManyAttemptsException.class, () -> attempts(1));
        assertEquals(900, error.getRetryAfterSeconds());
        assertEquals("Çok fazla deneme yapıldı. Lütfen 15 dakika sonra tekrar deneyin.", error.getMessage());
        // Engelliyken denemek süreyi uzatmaz.
        now = now.plusSeconds(899); blocked(() -> attempts(1));
        now = now.plusSeconds(1); assertDoesNotThrow(() -> attempts(5));
    }

    @Test void attackerCannotLockTheOwnerWhoUsesAnotherAddress() {
        attempts(5); blocked(() -> attempts(1));
        assertDoesNotThrow(() -> limiter.loginAttempt("198.51.100.7", EMAIL));
        assertDoesNotThrow(() -> limiter.loginAttempt(IP, "veli@example.test"));
    }

    @Test void rightPasswordResetsTheAccountCounter() {
        attempts(5); limiter.loginSucceeded(IP, EMAIL);
        assertDoesNotThrow(() -> attempts(5));
        blocked(() -> attempts(1));
    }

    @Test void manyAccountsFromOneAddressAreLimitedButSuccessfulLoginsAreNot() {
        for (int i = 0; i < 200; i++) { limiter.loginAttempt(IP, "ofis" + i + "@example.test"); limiter.loginSucceeded(IP, "ofis" + i + "@example.test"); }
        for (int i = 0; i < 50; i++) limiter.loginAttempt(IP, "hedef" + i + "@example.test");
        blocked(() -> limiter.loginAttempt(IP, "hedef50@example.test"));
    }

    @Test void ipv6NetworkCountsAsOneAddress() {
        for (int i = 1; i <= 5; i++) limiter.loginAttempt("2001:db8:1:2::" + i, EMAIL);
        blocked(() -> limiter.loginAttempt("2001:db8:1:2:aaaa::9", EMAIL));
        assertDoesNotThrow(() -> limiter.loginAttempt("2001:db8:1:3::1", EMAIL));
    }

    @Test void mailRequestsShareOneLimitPerAddress() {
        for (int i = 0; i < 20; i++) limiter.mailRequest(IP);
        blocked(() -> limiter.mailRequest(IP));
        assertDoesNotThrow(() -> limiter.mailRequest("198.51.100.7"));
        assertDoesNotThrow(() -> attempts(1));
    }

    @Test void parallelRequestsCannotPassTheLimit() throws Exception {
        AtomicInteger passed = new AtomicInteger();
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            for (int i = 0; i < 40; i++) pool.submit(() -> { try { limiter.loginAttempt(IP, EMAIL); passed.incrementAndGet(); } catch (TooManyAttemptsException ignored) { } });
        }
        assertEquals(5, passed.get());
    }

    @Test void loginEndpointAnswers429WithoutCheckingThePassword() throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.login(any(LoginRequest.class))).thenThrow(new com.example.staj1.exception.InvalidRequestException("Email veya şifre hatalı."));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthController(auth, new AuthCookies(false, "Strict"), limiter))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        // Harf farkıyla yazmak yeni bir sayaç açmaz.
        for (String email : new String[]{"ali@example.test", "ALI@example.test", "Ali@Example.test", "aLi@example.test", "alI@example.test"})
            mvc.perform(login(email)).andExpect(status().isBadRequest());
        mvc.perform(login(EMAIL)).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900")).andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        verify(auth, times(5)).login(any());
    }

    @Test void unverifiedAccountWithRightPasswordIsNotCountedAsWrongPassword() throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.login(any(LoginRequest.class))).thenThrow(new EmailNotVerifiedException("doğrulanmadı"));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthController(auth, new AuthCookies(false, "Strict"), limiter))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        for (int i = 0; i < 8; i++) mvc.perform(login(EMAIL)).andExpect(status().isForbidden());
    }

    static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(String email) {
        return post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\",\"password\":\"yanlis-sifre\"}");
    }
}
