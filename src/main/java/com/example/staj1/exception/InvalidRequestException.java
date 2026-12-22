package com.example.staj1.exception;

// Mesajı kullanıcıya gösterilmek üzere yazılmış geçersiz istek hatası (400).
// Kütüphanelerin attığı IllegalArgumentException'dan ayrılır; onların mesajı dışarı verilmez.
public class InvalidRequestException extends IllegalArgumentException {
    public InvalidRequestException(String message) { super(message); }
}
