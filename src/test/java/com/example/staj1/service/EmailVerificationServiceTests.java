package com.example.staj1.service;

import com.example.staj1.Dto.ResendVerificationRequest;
import com.example.staj1.Dto.VerifyEmailRequest;
import com.example.staj1.model.EmailVerificationToken;
import com.example.staj1.model.User;
import com.example.staj1.repository.EmailVerificationTokenRepository;
import com.example.staj1.repository.UserRepository;
import java.time.*;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EmailVerificationServiceTests {
    static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    static final String URL = "http://localhost:3000/verify-email";
    UserRepository users; EmailVerificationTokenRepository tokens; JavaMailSender mail;
    EmailVerificationService service; User user;

    @BeforeEach void setup() {
        users = mock(UserRepository.class); tokens = mock(EmailVerificationTokenRepository.class); mail = mock(JavaMailSender.class);
        service = new EmailVerificationService(users, tokens, mail, Clock.fixed(NOW, ZoneOffset.UTC), URL, "no-reply@example.test");
        user = new User(); user.setId(7); user.setName("Ayşe"); user.setEmail("ayse@example.test"); user.setRole("USER");
        user.setActive(true); user.setEmailVerified(false);
        when(users.findByEmail("ayse@example.test")).thenReturn(Optional.of(user));
        when(users.findById(7)).thenReturn(Optional.of(user));
    }

    String sentToken() {
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class); verify(mail).send(captor.capture());
        assertArrayEquals(new String[]{"ayse@example.test"}, captor.getValue().getTo());
        var matcher = Pattern.compile(Pattern.quote(URL) + "\\?token=([A-Za-z0-9_-]{43})").matcher(captor.getValue().getText());
        assertTrue(matcher.find(), captor.getValue().getText());
        return matcher.group(1);
    }

    EmailVerificationToken stored(String email, Instant expiresAt, Instant usedAt) {
        EmailVerificationToken token = new EmailVerificationToken(user, email, OneTimeToken.hash("baglanti"), NOW.minusSeconds(60), expiresAt);
        ReflectionTestUtils.setField(token, "id", 4L); ReflectionTestUtils.setField(token, "usedAt", usedAt);
        when(tokens.findByTokenHash(OneTimeToken.hash("baglanti"))).thenReturn(Optional.of(token));
        return token;
    }

    @Test void sendStoresOnlyHashForCurrentAddressAndClosesOlderLinks() {
        service.sendVerification(user);
        var saved = ArgumentCaptor.forClass(EmailVerificationToken.class); verify(tokens).save(saved.capture());
        String token = sentToken();
        assertEquals(OneTimeToken.hash(token), saved.getValue().getTokenHash());
        assertNotEquals(token, saved.getValue().getTokenHash());
        assertEquals("ayse@example.test", saved.getValue().getEmail());
        assertEquals(NOW.plus(Duration.ofHours(24)), saved.getValue().getExpiresAt());
        verify(tokens).expireUnusedForUser(7, NOW);
    }

    @Test void mailFailureDoesNotBreakRegistration() {
        doThrow(new MailSendException("kapalı")).when(mail).send(any(SimpleMailMessage.class));
        assertDoesNotThrow(() -> service.sendVerification(user));
        verify(tokens).save(any());
    }

    @Test void resendWorksOnlyForUnverifiedActiveAccountsOncePerMinute() {
        service.resend(new ResendVerificationRequest(" ayse@example.test "));
        sentToken();

        clearInvocations(mail);
        when(tokens.existsByUserIdAndCreatedAtAfter(7, NOW.minus(Duration.ofMinutes(1)))).thenReturn(true);
        service.resend(new ResendVerificationRequest("ayse@example.test"));
        verifyNoInteractions(mail);
    }

    @Test void resendSendsNothingForUnknownVerifiedOrInactiveAccounts() {
        service.resend(new ResendVerificationRequest("yok@example.test"));
        user.setEmailVerified(true); service.resend(new ResendVerificationRequest("ayse@example.test"));
        user.setEmailVerified(false); user.setActive(false); service.resend(new ResendVerificationRequest("ayse@example.test"));
        verifyNoInteractions(mail); verify(tokens, never()).save(any());
    }

    @Test void validLinkVerifiesOnce() {
        stored("ayse@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(1);
        service.verify(new VerifyEmailRequest("baglanti"));
        assertTrue(user.isEmailVerified());
        verify(users).save(user);
    }

    @Test void expiredUsedUnknownOrRacedLinksAreRejected() {
        stored("ayse@example.test", NOW.minusSeconds(1), null);
        assertEquals(EmailVerificationService.INVALID_LINK,
                assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti"))).getMessage());
        stored("ayse@example.test", NOW.plusSeconds(600), NOW.minusSeconds(5));
        assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti")));
        assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baska")));
        stored("ayse@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(0);
        assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti")));
        assertFalse(user.isEmailVerified()); verify(users, never()).save(any());
    }

    @Test void sendGoesToPendingAddressWhenThereIsOne() {
        user.setEmailVerified(true); user.setPendingEmail("yeni@example.test");
        service.sendVerification(user);
        var saved = ArgumentCaptor.forClass(EmailVerificationToken.class); verify(tokens).save(saved.capture());
        assertEquals("yeni@example.test", saved.getValue().getEmail());
        var mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class); verify(mail).send(mailCaptor.capture());
        assertArrayEquals(new String[]{"yeni@example.test"}, mailCaptor.getValue().getTo());
    }

    @Test void pendingLinkMovesAddressAndEndsSessions() {
        user.setEmailVerified(true); user.setPendingEmail("yeni@example.test");
        stored("yeni@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(1);
        service.verify(new VerifyEmailRequest("baglanti"));
        assertEquals("yeni@example.test", user.getEmail());
        assertNull(user.getPendingEmail());
        assertTrue(user.isEmailVerified());
        assertEquals(1, user.getTokenVersion());
        verify(users).save(user);
    }

    @Test void pendingAddressTakenMeanwhileIsRefusedAndCurrentAddressStays() {
        user.setEmailVerified(true); user.setPendingEmail("yeni@example.test");
        stored("yeni@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(1);
        when(users.existsByEmail("yeni@example.test")).thenReturn(true);
        assertEquals(EmailVerificationService.EMAIL_TAKEN,
                assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti"))).getMessage());
        assertEquals("ayse@example.test", user.getEmail());
        verify(users, never()).save(any());
    }

    @Test void linkForEarlierPendingAddressIsRefused() {
        user.setEmailVerified(true); user.setPendingEmail("dogru@example.test");
        stored("yanlis@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(1);
        assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti")));
        assertEquals("ayse@example.test", user.getEmail());
        verify(users, never()).save(any());
    }

    @Test void linkSentToOldAddressCannotVerifyNewAddress() {
        stored("eski@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(1);
        assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti")));
        assertFalse(user.isEmailVerified()); verify(users, never()).save(any());
    }

    @Test void inactiveAccountCannotVerify() {
        user.setActive(false);
        stored("ayse@example.test", NOW.plusSeconds(600), null);
        when(tokens.markUsed(4L, NOW)).thenReturn(1);
        assertThrows(IllegalArgumentException.class, () -> service.verify(new VerifyEmailRequest("baglanti")));
        assertFalse(user.isEmailVerified());
    }
}
