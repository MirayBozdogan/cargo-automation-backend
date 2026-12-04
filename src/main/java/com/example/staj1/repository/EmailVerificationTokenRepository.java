package com.example.staj1.repository;

import com.example.staj1.model.EmailVerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {

    Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

    boolean existsByUserIdAndCreatedAtAfter(Integer userId, Instant after);

    // Kullanılmamış eski bağlantıları kapatır; aynı anda yalnız en son gönderilen bağlantı geçerlidir.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update EmailVerificationToken t set t.usedAt = :now where t.user.id = :userId and t.usedAt is null")
    int expireUnusedForUser(@Param("userId") Integer userId, @Param("now") Instant now);

    // Koşullu güncelleme: aynı bağlantı iki istekle aynı anda kullanılırsa yalnız biri 1 döner.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update EmailVerificationToken t set t.usedAt = :now where t.id = :id and t.usedAt is null")
    int markUsed(@Param("id") Long id, @Param("now") Instant now);
}
