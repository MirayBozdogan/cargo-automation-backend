package com.example.staj1.service;

import com.example.staj1.exception.InvalidRequestException;
import com.example.staj1.Dto.ChangePasswordRequest;
import com.example.staj1.Dto.LoginRequest;
import com.example.staj1.Dto.RegisterRequest;
import com.example.staj1.exception.GlobalExceptionHandler.EmailNotVerifiedException;
import com.example.staj1.model.User;
import com.example.staj1.model.UserRole;
import com.example.staj1.repository.UserRepository;
import jakarta.transaction.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@Transactional
public class AuthService {

    // Hiçbir hesaba ait değil; rastgele bir değerin BCrypt özeti (güç 10, SecurityConfig ile aynı).
    static final String NO_ACCOUNT_HASH = "$2a$10$m5FMEB8OG5FXsvBOhBCK4OGuorcUilPoSUadz.9aaJq3R4JDZq0Ee";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailVerificationService emailVerificationService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailVerificationService emailVerificationService) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailVerificationService = emailVerificationService;
    }

    // BCrypt 72 bayttan sonrasını yok sayar; daha uzun şifre sessizce kısaltılmış gibi davranırdı.
    private static void requireBcryptLength(String password) {
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("Şifre UTF-8 biçiminde 72 baytı geçemez.");
        }
    }

    public void register(RegisterRequest request) {
        requireBcryptLength(request.getPassword());

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new InvalidRequestException("Bu email zaten kayıtlı.");
        }

        if (userRepository.existsByTc(request.getTc())) {
            throw new InvalidRequestException("Bu TC kimlik numarası zaten kayıtlı.");
        }

        if (userRepository.existsByTelNo(request.getTelNo())) {
            throw new InvalidRequestException("Bu telefon numarası zaten kayıtlı.");
        }

        User user = new User();

        user.setName(request.getName());
        user.setSurname(request.getSurname());
        user.setEmail(request.getEmail());
        user.setAge(request.getAge());
        user.setTc(request.getTc());
        user.setTelNo(request.getTelNo());

        user.setPassword(
                passwordEncoder.encode(request.getPassword())
        );

        user.setRole(UserRole.USER.name());
        // Müşteri, e-postasındaki bağlantıyı açana kadar giriş yapamaz.
        user.setEmailVerified(false);

        userRepository.save(user);
        emailVerificationService.sendVerification(user);
    }


    public String login(LoginRequest request) {

        User user = userRepository.findByEmail(request.getEmail()).orElse(null);
        // Hesap yoksa da aynı süren bir karşılaştırma yapılır; yanıt süresinden hesabın varlığı anlaşılmaz.
        String hash = user == null || user.getPassword() == null ? NO_ACCOUNT_HASH : user.getPassword();
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), hash);

        if (user == null || user.getPassword() == null || !passwordMatches) {
            throw new InvalidRequestException("Email veya şifre hatalı.");
        }

        // Yalnız şifreyi bilen kişi hesabın pasif olduğunu öğrenir.
        if (!user.isEnabled()) {
            throw new InvalidRequestException("Bu hesap pasif. Giriş yapamazsınız.");
        }

        // Şifre doğrulandıktan sonra kontrol edilir; yanlış şifreyle hesabın doğrulanma durumu öğrenilemez.
        if (!user.isEmailVerified()) {
            throw new EmailNotVerifiedException(
                    "E-posta adresin henüz doğrulanmadı. Gelen kutundaki bağlantıyı aç veya yeni bağlantı iste.");
        }

        return jwtService.generateToken(user);
    }

    // Hesabın bütün eski oturumlarını geçersiz kılar ve bu cihaz için yeni bir oturum anahtarı döner.
    public String changePassword(String email, ChangePasswordRequest request) {
        requireBcryptLength(request.getNewPassword());

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidRequestException("Kullanıcı bulunamadı."));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new InvalidRequestException("Mevcut şifre hatalı.");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new InvalidRequestException("Yeni şifre mevcut şifreyle aynı olamaz.");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        return jwtService.generateToken(user);
    }

    // Sürüm artınca bu hesap için o ana kadar verilmiş bütün oturum anahtarları (bu cihazınki dahil) reddedilir.
    public void logoutAllSessions(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidRequestException("Kullanıcı bulunamadı."));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }
}
