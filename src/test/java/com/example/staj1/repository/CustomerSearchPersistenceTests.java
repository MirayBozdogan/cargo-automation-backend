package com.example.staj1.repository;

import com.example.staj1.model.User;
import com.example.staj1.specification.UserSpecification;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class CustomerSearchPersistenceTests {
    @Autowired UserRepository users;

    private String save(String name, String surname) {
        User user = new User(); user.setName(name); user.setSurname(surname);
        user.setEmail(UUID.randomUUID() + "@example.test"); user.setRole("USER");
        return users.saveAndFlush(user).getEmail();
    }
    private boolean finds(String field, String value, String email) {
        return users.findAll(UserSpecification.filter(Map.of(field, value))).stream()
                .anyMatch(user -> email.equals(user.getEmail()));
    }

    @Test void turkishLettersMatchInEveryCase() {
        String email = save("İpek", "Yılmaz");
        for (String value : List.of("Yılmaz", "YILMAZ", "yılmaz", "yilmaz", "ılma"))
            assertTrue(finds("surname", value, email), value);
        for (String value : List.of("İpek", "İPEK", "ipek", "IPEK"))
            assertTrue(finds("name", value, email), value);
        assertFalse(finds("surname", "Yıldız", email));
    }
    @Test void otherTurkishLettersAndEmailStillMatch() {
        String email = save("Çağrı", "Öztürk");
        assertTrue(finds("name", "ÇAĞRI", email));
        assertTrue(finds("surname", "ÖZTÜRK", email));
        assertTrue(finds("email", email.toUpperCase(Locale.ROOT), email));
    }
}
