package com.example.staj1.security;

import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Şifre denemelerini ve e-posta gönderen istekleri sınırlar.
 * Giriş sayacı hesap + adres çiftine bağlıdır: saldırgan başkasının hesabını her yerden kilitleyemez,
 * yalnız kendi adresinden deneyemez hâle gelir. Tek adresten çok sayıda hesabı denemeyi ikinci sayaç durdurur.
 * Sayaçlar bellektedir; uygulama yeniden başlayınca sıfırlanır ve birden çok sunucu arasında paylaşılmaz.
 */
@Component
public class AuthRateLimiter {

    static final Duration WINDOW = Duration.ofMinutes(15);
    static final int LOGIN_PER_ACCOUNT = 5;
    static final int LOGIN_PER_ADDRESS = 50;
    static final int MAIL_PER_ADDRESS = 20;
    private static final int CLEANUP_SIZE = 10_000;

    private record Counter(int count, Instant resetAt) {
    }

    private final ConcurrentHashMap<String, Counter> counters = new ConcurrentHashMap<>();
    private final Clock clock;

    public AuthRateLimiter() {
        this(Clock.systemUTC());
    }

    AuthRateLimiter(Clock clock) {
        this.clock = clock;
    }

    // Şifre kontrolünden önce sayılır; aynı anda gönderilen istekler sınırı aşamaz.
    public void loginAttempt(String remoteAddress, String email) {
        String address = network(remoteAddress);
        count("login-ip:" + address, LOGIN_PER_ADDRESS);
        count(accountKey(address, email), LOGIN_PER_ACCOUNT);
    }

    // Doğru şifre: bu hesabın sayacı sıfırlanır, başarılı giriş adres sınırından düşülür.
    public void loginSucceeded(String remoteAddress, String email) {
        String address = network(remoteAddress);
        counters.remove(accountKey(address, email));
        counters.computeIfPresent("login-ip:" + address, (key, counter) ->
                counter.count() <= 1 ? null : new Counter(counter.count() - 1, counter.resetAt()));
    }

    // Kayıt, şifre sıfırlama ve doğrulama bağlantısı isteme aynı sınırı paylaşır.
    public void mailRequest(String remoteAddress) {
        count("mail-ip:" + network(remoteAddress), MAIL_PER_ADDRESS);
    }

    private void count(String key, int limit) {
        Instant now = clock.instant();
        if (counters.size() > CLEANUP_SIZE) {
            counters.values().removeIf(counter -> !counter.resetAt().isAfter(now));
        }
        Counter counter = counters.compute(key, (ignored, current) ->
                current == null || !current.resetAt().isAfter(now)
                        ? new Counter(1, now.plus(WINDOW))
                        // Sınır aşıldıktan sonraki istekler süreyi uzatmaz.
                        : new Counter(Math.min(current.count() + 1, limit + 1), current.resetAt()));
        if (counter.count() > limit) {
            throw new TooManyAttemptsException(Duration.between(now, counter.resetAt()));
        }
    }

    private static String accountKey(String address, String email) {
        return "login:" + address + ":" + email;
    }

    // IPv6'da bir kullanıcı /64 ağının bütün adreslerini kullanabilir; ağın tamamı tek adres sayılır.
    private static String network(String remoteAddress) {
        if (remoteAddress == null || remoteAddress.indexOf(':') < 0) {
            return String.valueOf(remoteAddress);
        }
        try {
            byte[] bytes = InetAddress.getByName(remoteAddress).getAddress();
            return bytes.length == 16 ? Arrays.toString(Arrays.copyOf(bytes, 8)) : remoteAddress;
        } catch (UnknownHostException ex) {
            return remoteAddress;
        }
    }

    public static class TooManyAttemptsException extends RuntimeException {

        private final long retryAfterSeconds;

        public TooManyAttemptsException(Duration wait) {
            super("Çok fazla deneme yapıldı. Lütfen " + Math.max(1, (wait.toSeconds() + 59) / 60) + " dakika sonra tekrar deneyin.");
            this.retryAfterSeconds = Math.max(1, wait.toSeconds());
        }

        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }
    }
}
