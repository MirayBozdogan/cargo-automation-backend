package com.example.staj1.model;

import java.util.Locale;

// "Ali@x.com" ile "ali@x.com" aynı posta kutusudur; adresler her yerde boşluksuz ve küçük harfle tutulur.
public final class EmailAddress {

    private EmailAddress() {
    }

    public static String normalize(String email) {
        // Locale.ROOT: Türkçe ayarlı bir sunucuda "I" harfi "ı" olmasın.
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
