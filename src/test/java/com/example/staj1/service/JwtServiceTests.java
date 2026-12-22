package com.example.staj1.service;

import com.example.staj1.model.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTests {
    static final String SECRET = Base64.getEncoder().encodeToString("test-anahtari-en-az-otuz-iki-bayt-uzunlukta".getBytes());
    JwtService jwt; User user;

    @BeforeEach void setup() {
        jwt = new JwtService(); ReflectionTestUtils.setField(jwt, "secretKey", SECRET);
        user = new User(); user.setId(7); user.setEmail("musteri@example.test"); user.setRole("USER");
    }

    @Test void tokenIsValidForCurrentVersion() {
        user.setTokenVersion(3);
        assertTrue(jwt.isTokenValid(jwt.generateToken(user), user));
    }

    @Test void raisingVersionInvalidatesEarlierTokens() {
        String before = jwt.generateToken(user);
        user.setTokenVersion(1);
        assertFalse(jwt.isTokenValid(before, user));
        assertTrue(jwt.isTokenValid(jwt.generateToken(user), user));
    }

    @Test void tokenWithoutVersionClaimIsRejected() {
        String unversioned = Jwts.builder().setSubject("7").setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), SignatureAlgorithm.HS256).compact();
        assertFalse(jwt.isTokenValid(unversioned, user));
    }

    @Test void tokenCarriesUserIdInsteadOfEmail() {
        String token = jwt.generateToken(user);
        assertEquals(7, jwt.extractUserId(token));
        assertFalse(new String(Base64.getUrlDecoder().decode(token.split("\\.")[1])).contains("example.test"));
    }

    @Test void tokenForAnotherAccountIsRejectedEvenWithSameEmail() {
        String token = jwt.generateToken(user);
        User other = new User(); other.setId(8); other.setEmail(user.getEmail()); other.setRole("USER");
        assertFalse(jwt.isTokenValid(token, other));
    }
}
