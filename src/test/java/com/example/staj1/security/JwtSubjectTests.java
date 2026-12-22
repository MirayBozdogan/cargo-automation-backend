package com.example.staj1.security;

import com.example.staj1.model.User;
import com.example.staj1.repository.UserRepository;
import com.example.staj1.service.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import java.util.Date;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Oturum anahtarı hesabı e-postayla değil kullanıcı id'siyle tanır: adres el değiştirse de anahtar sahibinde kalır.
class JwtSubjectTests {
    static final String SECRET = "Y2FyZ28tdGVzdHMtb25seS1rZXktMzItYnl0ZXMtbG9uZw==";
    static final String SHARED = "ortak@example.test";
    JwtService jwt = new JwtService();
    UserRepository users = mock(UserRepository.class);
    MockHttpServletResponse response;

    @BeforeEach void setup() { ReflectionTestUtils.setField(jwt, "secretKey", SECRET); }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    User account(int id, String email) {
        User user = new User(); user.setId(id); user.setEmail(email); user.setRole("USER");
        when(users.findById(id)).thenReturn(Optional.of(user));
        return user;
    }
    // İsteği gerçek filtreden geçirir; oturum açıldıysa hesabı, reddedildiyse null döner.
    User sessionOf(String token) throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/users/me");
        request.addHeader("Authorization", "Bearer " + token);
        response = new MockHttpServletResponse();
        new JwtAuthenticationFilter(jwt, users, new AuthCookies(false, "Strict")).doFilter(request, response, mock(FilterChain.class));
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : (User) authentication.getPrincipal();
    }

    @Test void oldTokenDoesNotOpenNewAccountThatTookTheFreedEmail() throws Exception {
        User first = account(5, SHARED);
        String oldToken = jwt.generateToken(first);
        // İlk hesap adresini taşır (sürümü artar); boşalan adresle açılan yeni hesabın sürümü 0'dır.
        first.setEmail("yeni@example.test"); first.setTokenVersion(1);
        User second = account(9, SHARED);
        when(users.findByEmail(SHARED)).thenReturn(Optional.of(second));

        assertNull(sessionOf(oldToken));
        assertEquals(401, response.getStatus());
        assertEquals(9, sessionOf(jwt.generateToken(second)).getId());
    }

    @Test void sessionSurvivesWhenOnlyTheEmailTextChanges() throws Exception {
        User user = account(5, "Ali@example.test");
        String token = jwt.generateToken(user);
        user.setEmail("ali@example.test"); // büyük/küçük harf düzeltmesi; sürüm artmaz
        assertEquals(5, sessionOf(token).getId());
    }

    @Test void previousFormatWithEmailSubjectIsRejectedAndCookieCleared() throws Exception {
        User user = account(5, SHARED);
        when(users.findByEmail(SHARED)).thenReturn(Optional.of(user));
        String previous = Jwts.builder().setSubject(SHARED).claim("ver", 0)
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), SignatureAlgorithm.HS256).compact();

        assertNull(sessionOf(previous));
        assertEquals(401, response.getStatus());
        assertTrue(response.getHeader("Set-Cookie").contains("Max-Age=0"));
    }

    @Test void deletedAccountTokenIsRejected() throws Exception {
        User user = account(5, SHARED);
        String token = jwt.generateToken(user);
        when(users.findById(5)).thenReturn(Optional.empty());
        assertNull(sessionOf(token));
        assertEquals(401, response.getStatus());
    }
}
