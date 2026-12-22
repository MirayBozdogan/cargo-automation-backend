package com.example.staj1.repository;

import com.example.staj1.Dto.LoginRequest;
import com.example.staj1.Dto.RegisterRequest;
import com.example.staj1.Dto.ResendVerificationRequest;
import com.example.staj1.Dto.VerifyEmailRequest;
import com.example.staj1.exception.GlobalExceptionHandler.EmailNotVerifiedException;
import com.example.staj1.model.User;
import com.example.staj1.service.AuthService;
import com.example.staj1.service.EmailVerificationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Gerçek şemayla (V4) kayıt → doğrulama → giriş akışı; e-posta gönderimi taklit edilir.
@SpringBootTest
@Transactional
class EmailVerificationPersistenceTests {
    @Autowired AuthService auth;
    @Autowired EmailVerificationService verification;
    @Autowired UserRepository users;
    @PersistenceContext EntityManager em;
    @MockitoBean JavaMailSender mail;
    String email;

    @BeforeEach void register() {
        long n = ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L);
        email = "dogrulama-" + n + "@example.test";
        RegisterRequest request = new RegisterRequest();
        request.setName("Deneme"); request.setSurname("Kullanici"); request.setEmail(email); request.setAge(25);
        request.setTc("9" + n); request.setTelNo("05" + String.valueOf(n).substring(1)); request.setPassword("dogru-sifre-1");
        auth.register(request);
        em.flush();
    }

    String lastLink() {
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class); verify(mail, atLeastOnce()).send(captor.capture());
        var matcher = Pattern.compile("\\?token=([A-Za-z0-9_-]{43})").matcher(captor.getValue().getText());
        assertTrue(matcher.find()); return matcher.group(1);
    }

    LoginRequest login() {
        LoginRequest request = new LoginRequest(); request.setEmail(email); request.setPassword("dogru-sifre-1"); return request;
    }

    @Test void newCustomerCanLoginOnlyAfterVerifying() {
        assertFalse(users.findByEmail(email).orElseThrow().isEmailVerified());
        assertThrows(EmailNotVerifiedException.class, () -> auth.login(login()));

        String token = lastLink();
        verification.verify(new VerifyEmailRequest(token));
        em.flush(); em.clear();
        assertTrue(users.findByEmail(email).orElseThrow().isEmailVerified());
        assertNotNull(auth.login(login()));
        assertThrows(IllegalArgumentException.class, () -> verification.verify(new VerifyEmailRequest(token)));
    }

    @Test void letterCaseNeitherBlocksLoginNorOpensSecondAccount() {
        verification.verify(new VerifyEmailRequest(lastLink()));
        LoginRequest upper = login(); upper.setEmail(" " + email.toUpperCase(java.util.Locale.ROOT) + " ");
        assertNotNull(auth.login(upper));

        RegisterRequest second = new RegisterRequest(); second.setEmail(email.toUpperCase(java.util.Locale.ROOT)); second.setPassword("dogru-sifre-1");
        assertThrows(IllegalArgumentException.class, () -> auth.register(second));
    }

    @Test void databaseRejectsUppercaseEmail() {
        var error = assertThrows(jakarta.persistence.PersistenceException.class, () ->
                em.createNativeQuery("update users set email = upper(email) where email = :email").setParameter("email", email).executeUpdate());
        assertTrue(error.getMessage().contains("users_email_lowercase"));
    }

    @Test void resentLinkClosesTheEarlierOne() {
        String first = lastLink();
        // Bir dakikalık sınırı aşmak için ilk bağlantının oluşturulma zamanı geriye alınır.
        em.createNativeQuery("update email_verification_tokens set created_at = created_at - interval '2 minutes' where email = :email")
                .setParameter("email", email).executeUpdate();
        clearInvocations(mail);
        verification.resend(new ResendVerificationRequest(email));
        String second = lastLink();
        assertThrows(IllegalArgumentException.class, () -> verification.verify(new VerifyEmailRequest(first)));
        verification.verify(new VerifyEmailRequest(second));
    }

    @Test void emailChangeWaitsUntilNewAddressIsVerified() {
        verification.verify(new VerifyEmailRequest(lastLink()));
        em.flush(); em.clear();
        User user = users.findByEmail(email).orElseThrow();
        user.setPendingEmail("yeni-" + email);
        clearInvocations(mail);
        verification.sendVerification(users.saveAndFlush(user));
        String link = lastLink();

        // Doğrulamadan önce giriş eski adresle sürer.
        assertNotNull(auth.login(login()));
        verification.verify(new VerifyEmailRequest(link));
        em.flush(); em.clear();
        User moved = users.findById(user.getId()).orElseThrow();
        assertEquals("yeni-" + email, moved.getEmail());
        assertNull(moved.getPendingEmail());
        assertTrue(users.findByEmail(email).isEmpty());
    }

    @Test void accountsWithoutExplicitValueAreVerifiedByDefault() {
        // V4 öncesi hesaplar ve yöneticinin açtığı hesaplar için sütun varsayılanı true olmalıdır.
        em.createNativeQuery("insert into users (name, surname, email, role, active) values ('Eski', 'Hesap', :email, 'USER', true)")
                .setParameter("email", "eski-" + email).executeUpdate();
        em.clear();
        User old = users.findByEmail("eski-" + email).orElseThrow();
        assertTrue(old.isEmailVerified());
        assertTrue(new User().isEmailVerified());
    }
}
