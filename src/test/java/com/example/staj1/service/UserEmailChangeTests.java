package com.example.staj1.service;

import com.example.staj1.Dto.UserRequest;
import com.example.staj1.model.User;
import com.example.staj1.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserEmailChangeTests {
    UserRepository users = mock(UserRepository.class);
    EmailVerificationService verification = mock(EmailVerificationService.class);
    UserService service = new UserService(users, verification);
    User current = new User();

    @BeforeEach void setup() {
        current.setId(7); current.setEmail("ayse@example.test"); current.setRole("USER"); current.setTc("12345678901"); current.setTelNo("05000000000");
        when(users.findByEmail("ayse@example.test")).thenReturn(Optional.of(current));
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("ayse@example.test", null));
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    UserRequest request(String email) {
        UserRequest request = new UserRequest();
        request.setName("Ayşe"); request.setSurname("Yılmaz"); request.setEmail(email); request.setAge(30);
        request.setTc("12345678901"); request.setTelNo("05000000000");
        return request;
    }

    @Test void newEmailWaitsForVerificationAndLoginAddressStays() {
        User saved = service.guncelle(7, request("yeni@example.test"));
        assertEquals("ayse@example.test", saved.getEmail());
        assertEquals("yeni@example.test", saved.getPendingEmail());
        assertTrue(saved.isEmailVerified());
        verify(verification).sendVerification(saved);
    }

    @Test void mistypedPendingEmailCanBeReplaced() {
        service.guncelle(7, request("yeni@exmple.test"));
        service.guncelle(7, request("yeni@example.test"));
        assertEquals("ayse@example.test", current.getEmail());
        assertEquals("yeni@example.test", current.getPendingEmail());
        verify(verification, times(2)).sendVerification(current);
    }

    @Test void unchangedOrOnlyCaseChangedEmailNeedsNoVerification() {
        service.guncelle(7, request("ayse@example.test"));
        service.guncelle(7, request("Ayse@Example.test"));
        assertEquals("ayse@example.test", current.getEmail());
        assertNull(current.getPendingEmail());
        assertTrue(current.isEmailVerified());
        verifyNoInteractions(verification);
    }

    @Test void anotherAccountCannotBeUpdated() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.guncelle(8, request("yeni@example.test")));
        verify(users, never()).save(any());
        verifyNoInteractions(verification);
    }
}
