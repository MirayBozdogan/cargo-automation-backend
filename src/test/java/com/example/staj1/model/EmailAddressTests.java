package com.example.staj1.model;

import com.example.staj1.Dto.LoginRequest;
import java.util.Locale;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class EmailAddressTests {
    @Test void trimsAndLowercases() {
        assertEquals("ali@example.test", EmailAddress.normalize("  Ali@Example.TEST "));
        assertNull(EmailAddress.normalize(null));
    }

    @Test void turkishServerLocaleDoesNotChangeTheLetterI() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("irmak@example.test", EmailAddress.normalize("IRMAK@EXAMPLE.TEST"));
        } finally { Locale.setDefault(before); }
    }

    @Test void requestsAndAccountsKeepTheNormalizedAddress() {
        assertEquals("ali@example.test", new LoginRequest("ALI@example.test", "x").getEmail());
        User user = new User(); user.setEmail("Ali@Example.test"); user.setPendingEmail("Yeni@Example.test");
        assertEquals("ali@example.test", user.getEmail());
        assertEquals("yeni@example.test", user.getPendingEmail());
    }
}
