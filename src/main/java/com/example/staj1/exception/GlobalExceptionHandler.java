package com.example.staj1.exception;

import jakarta.persistence.EntityNotFoundException;
import com.example.staj1.security.AuthRateLimiter.TooManyAttemptsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice // hata olduğunda JSON döndürecek.
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String INVALID_REQUEST = "Geçersiz istek.";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationException(
            MethodArgumentNotValidException ex) {

        Map<String, String> error = new HashMap<>();

        String message = ex.getBindingResult()
                .getFieldErrors()
                .get(0)
                .getDefaultMessage();

        error.put("message", message);

        return ResponseEntity
                .badRequest()
                .body(error);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleMessageNotReadable(
            HttpMessageNotReadableException ex) {

        Map<String, String> error = new HashMap<>();

        if (ex.getMessage() != null &&
                ex.getMessage().contains("Metin değeri girilmelidir.")) {

            error.put("message", "Metin değeri girilmelidir.");

        } else if (ex.getMessage() != null &&
                ex.getMessage().contains("Değer sayı olmalıdır.")) {

            error.put("message", "Değer sayı olmalıdır.");

        } else {

            error.put("message", "Geçersiz istek.");
        }

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }
    // Şifre doğru ama e-posta doğrulanmamış. Arayüz "code" alanına bakıp yeni bağlantı isteme seçeneğini gösterir.
    public static class EmailNotVerifiedException extends RuntimeException {

        public EmailNotVerifiedException(String message) {
            super(message);
        }
    }
    @ExceptionHandler(EmailNotVerifiedException.class)
    public ResponseEntity<Map<String, String>> handleEmailNotVerified(
            EmailNotVerifiedException ex) {

        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", ex.getMessage(), "code", "EMAIL_NOT_VERIFIED"));
    }
    @ExceptionHandler(TooManyAttemptsException.class)
    public ResponseEntity<Map<String, String>> handleTooManyAttempts(
            TooManyAttemptsException ex) {

        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(Map.of("message", ex.getMessage(), "code", "TOO_MANY_ATTEMPTS"));
    }
    public static class DuplicateResourceException extends RuntimeException {

        public DuplicateResourceException(String message) {
            super(message);
        }
    }
    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateResource(
            DuplicateResourceException ex) {

        Map<String, String> error = new HashMap<>();
        error.put("message", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }
    
    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleEntityNotFound(
            EntityNotFoundException ex) {

        Map<String, String> error = new HashMap<>();
        error.put("message", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(error);
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRequest(InvalidRequestException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    // Kütüphanelerden gelen hatalar: mesaj teknik ve İngilizce olabileceği için yalnız loga yazılır.
    @ExceptionHandler({IllegalArgumentException.class, PropertyReferenceException.class, TypeMismatchException.class})
    public ResponseEntity<Map<String, String>> handleTechnicalBadRequest(Exception ex) {
        log.warn("Geçersiz istek", ex);
        return ResponseEntity.badRequest().body(Map.of("message", INVALID_REQUEST));
    }

    // Örneğin aynı e-postayla aynı anda yapılan iki kayıt: ön kontrolü ikisi de geçer, veritabanı birini reddeder.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Veritabanı kısıtı isteği reddetti", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "Bu bilgiler mevcut kayıtlarla çakışıyor. Kontrol edip tekrar deneyin."));
    }

    // Diğer bütün hatalar. Ayrıntı loga yazılır, kullanıcıya genel bir mesaj gider.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleUnexpected(Exception ex) {
        // Spring'in kendi hataları (404, 405, 415 ...) durum kodunu ve başlıklarını korur.
        if (ex instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
            String message = switch (response.getStatusCode().value()) {
                case 404 -> "İstenen kaynak bulunamadı.";
                case 405 -> "Bu işlem desteklenmiyor.";
                default -> INVALID_REQUEST;
            };
            return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders())
                    .body(Map.of("message", message));
        }
        log.error("Beklenmeyen hata", ex);
        return ResponseEntity.internalServerError()
                .body(Map.of("message", "Beklenmeyen bir hata oluştu. Lütfen daha sonra tekrar deneyin."));
    }
    public static class PriceNotFoundException extends RuntimeException {

        public PriceNotFoundException(String message) {
            super(message);
        }
    }
    @ExceptionHandler(PriceNotFoundException.class)
    public ResponseEntity<String> handlePriceNotFound(PriceNotFoundException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ex.getMessage());
    }
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(
            AccessDeniedException ex) {

        Map<String, String> error = new HashMap<>();
        error.put("message", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(error);
    }

    @ExceptionHandler(ShipmentStateException.class)
    public ResponseEntity<Map<String, String>> handleShipmentState(ShipmentStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(PriceRangeConflictException.class)
    public ResponseEntity<Map<String, String>> handlePriceRangeConflict(PriceRangeConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", ex.getMessage()));
    }

}