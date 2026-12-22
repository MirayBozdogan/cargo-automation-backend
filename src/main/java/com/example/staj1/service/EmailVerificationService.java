package com.example.staj1.service;

import com.example.staj1.exception.InvalidRequestException;
import com.example.staj1.Dto.ResendVerificationRequest;
import com.example.staj1.Dto.VerifyEmailRequest;
import com.example.staj1.model.EmailVerificationToken;
import com.example.staj1.model.User;
import com.example.staj1.repository.EmailVerificationTokenRepository;
import com.example.staj1.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    static final Duration TOKEN_LIFETIME = Duration.ofHours(24);
    // "Tekrar gönder" ile aynı hesaba art arda e-posta gönderilmesini sınırlar.
    static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
    static final String INVALID_LINK = "Doğrulama bağlantısı geçersiz veya süresi dolmuş. Giriş ekranından yeni bir bağlantı isteyebilirsin.";
    static final String EMAIL_TAKEN = "Bu e-posta adresi bu arada başka bir hesaba kaydedilmiş. Profilinden farklı bir adres girebilirsin.";

    private final UserRepository users;
    private final EmailVerificationTokenRepository tokens;
    private final JavaMailSender mailSender;
    private final Clock clock;
    private final String verifyUrl;
    private final String mailFrom;

    @Autowired
    public EmailVerificationService(UserRepository users, EmailVerificationTokenRepository tokens,
                                    JavaMailSender mailSender,
                                    @Value("${app.email-verification.url}") String verifyUrl,
                                    @Value("${app.mail.from}") String mailFrom) {
        this(users, tokens, mailSender, Clock.systemUTC(), verifyUrl, mailFrom);
    }

    EmailVerificationService(UserRepository users, EmailVerificationTokenRepository tokens,
                             JavaMailSender mailSender, Clock clock, String verifyUrl, String mailFrom) {
        this.users = users;
        this.tokens = tokens;
        this.mailSender = mailSender;
        this.clock = clock;
        this.verifyUrl = verifyUrl;
        this.mailFrom = mailFrom;
    }

    // Kayıttan veya e-posta değişikliğinden hemen sonra çağrılır; önceki bağlantılar kapanır.
    // Bekleyen bir değişiklik varsa bağlantı yeni adrese, yoksa hesabın adresine gider.
    // E-posta gönderilemezse işlem bozulmaz; kullanıcı yeni bağlantı isteyebilir.
    @Transactional
    public void sendVerification(User user) {
        String address = user.getPendingEmail() != null ? user.getPendingEmail() : user.getEmail();
        Instant now = clock.instant();
        tokens.expireUnusedForUser(user.getId(), now);
        String token = OneTimeToken.generate();
        tokens.save(new EmailVerificationToken(user, address, OneTimeToken.hash(token), now, now.plus(TOKEN_LIFETIME)));

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(address);
        message.setSubject("Kargo Otomasyonu e-posta doğrulama");
        message.setText("Merhaba " + user.getName() + ",\n\n"
                + "E-posta adresini doğrulamak için aşağıdaki bağlantıyı aç. Bağlantı "
                + TOKEN_LIFETIME.toHours() + " saat geçerlidir ve yalnız bir kez kullanılabilir.\n\n"
                + verifyUrl + "?token=" + token + "\n\n"
                + "Bu hesabı sen açmadıysan bu e-postayı yok sayabilirsin.\n");
        try {
            mailSender.send(message);
        } catch (MailException ex) {
            // Bağlantı ve e-posta adresi log'a yazılmaz.
            log.warn("Doğrulama e-postası gönderilemedi (kullanıcı id {}): {}", user.getId(), ex.getMessage());
        }
    }

    // Hesap olsun olmasın aynı yanıt döner; böylece bu uç noktayla hangi e-postaların kayıtlı olduğu öğrenilemez.
    @Transactional
    public void resend(ResendVerificationRequest request) {
        User user = users.findByEmail(request.getEmail()).orElse(null);
        if (user == null || !user.isEnabled() || user.isEmailVerified()) {
            return;
        }
        if (tokens.existsByUserIdAndCreatedAtAfter(user.getId(), clock.instant().minus(RESEND_INTERVAL))) {
            return;
        }
        sendVerification(user);
    }

    @Transactional
    public void verify(VerifyEmailRequest request) {
        Instant now = clock.instant();
        EmailVerificationToken token = tokens.findByTokenHash(OneTimeToken.hash(request.getToken()))
                .filter(found -> found.getUsedAt() == null && found.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new InvalidRequestException(INVALID_LINK));
        String sentTo = token.getEmail();
        Integer userId = token.getUser().getId();
        if (tokens.markUsed(token.getId(), now) != 1) {
            throw new InvalidRequestException(INVALID_LINK);
        }

        User user = users.findById(userId).orElseThrow(() -> new InvalidRequestException(INVALID_LINK));
        if (!user.isEnabled()) {
            throw new InvalidRequestException(INVALID_LINK);
        }
        if (user.getPendingEmail() != null && sentTo.equalsIgnoreCase(user.getPendingEmail())) {
            // Bekleyen adres bu arada başka bir hesaba kaydedildiyse taşınamaz; mevcut adres aynen kalır.
            if (users.existsByEmail(user.getPendingEmail())) {
                throw new InvalidRequestException(EMAIL_TAKEN);
            }
            user.setEmail(user.getPendingEmail());
            user.setPendingEmail(null);
            user.setEmailVerified(true);
            // Giriş adresi değişti: açık oturumlar kapanır, yeni adresle giriş yapılır.
            user.setTokenVersion(user.getTokenVersion() + 1);
            users.save(user);
            return;
        }
        // Gönderildikten sonra adres değiştiyse eski bağlantı işe yaramaz.
        if (!sentTo.equalsIgnoreCase(user.getEmail())) {
            throw new InvalidRequestException(INVALID_LINK);
        }
        user.setEmailVerified(true);
        users.save(user);
    }
}
