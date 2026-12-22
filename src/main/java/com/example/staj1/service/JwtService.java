package com.example.staj1.service;

import com.example.staj1.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;

@Service
public class JwtService {

    @Value("${jwt.secret}")
    private String secretKey;

    private static final long EXPIRATION_TIME = 1000 * 60 * 60 * 24; // 24 saat
    static final String TOKEN_VERSION_CLAIM = "ver";

    // JWT oluşturur. Konu (sub) e-posta değil kullanıcı id'sidir: e-posta el değiştirebilir, id değişmez.
    public String generateToken(User user) {
        return Jwts.builder()
                .setSubject(String.valueOf(user.getId()))
                .claim(TOKEN_VERSION_CLAIM, user.getTokenVersion())
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + EXPIRATION_TIME))
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)
                .compact();
    }


    // Konusu sayı olmayan anahtar (e-posta taşıyan eski sürüm dahil) IllegalArgumentException ile reddedilir.
    public Integer extractUserId(String token) {
        return Integer.valueOf(getAllClaims(token).getSubject());
    }


    public boolean isTokenValid(String token, User user) {
        Claims claims = getAllClaims(token);
        Number version = claims.get(TOKEN_VERSION_CLAIM, Number.class);

        return claims.getSubject().equals(String.valueOf(user.getId()))
                && version != null && version.intValue() == user.getTokenVersion()
                && !claims.getExpiration().before(new Date());
    }

    // Token içindeki bilgileri alır
    private Claims getAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSignInKey())
                .build()
                .parseClaimsJws(token)
                .getBody(); //JWT'nin payload kısmındaki bilgileri (Claims) alıyor.
    }

    // Secret key'i güvenlik anahtarına çevirir
    private Key getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes); // Keys sınıfının hazır statik metodudur.
        // Kendisine verilen byte dizisini alır ve HMAC-SHA şifreleme algoritmalarında (örneğin HS256)
        // kullanılmak üzere resmi bir Key nesnesine dönüştürür.
    }
}