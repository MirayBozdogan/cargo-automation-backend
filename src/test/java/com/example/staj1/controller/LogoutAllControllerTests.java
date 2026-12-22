package com.example.staj1.controller;

import com.example.staj1.exception.GlobalExceptionHandler;
import com.example.staj1.model.User;
import com.example.staj1.repository.UserRepository;
import com.example.staj1.security.AuthCookies;
import com.example.staj1.security.JwtAuthenticationFilter;
import com.example.staj1.service.AuthService;
import com.example.staj1.service.EmailVerificationService;
import com.example.staj1.service.JwtService;
import jakarta.servlet.FilterChain;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LogoutAllControllerTests {
    static final String EMAIL = "musteri@example.test";
    // Gerçek imzalama: sürüm kontrolünün eski anahtarı gerçekten reddettiği görülür.
    JwtService jwt = new JwtService();
    UserRepository users = mock(UserRepository.class);
    User user = new User();
    MockMvc mvc;

    @BeforeEach void setup() {
        org.springframework.test.util.ReflectionTestUtils.setField(jwt, "secretKey", "Y2FyZ28tdGVzdHMtb25seS1rZXktMzItYnl0ZXMtbG9uZw==");
        user.setId(5); user.setEmail(EMAIL); user.setRole("USER"); user.setActive(true);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(users.findById(5)).thenReturn(Optional.of(user));
        mvc = MockMvcBuilders.standaloneSetup(new AccountController(
                        new AuthService(users, mock(PasswordEncoder.class), jwt, mock(EmailVerificationService.class)),
                        new AuthCookies(false, "Strict")))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    int filterStatus(String token) throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest(); request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new JwtAuthenticationFilter(jwt, users, new AuthCookies(false, "Strict")).doFilter(request, response, mock(FilterChain.class));
        return response.getStatus();
    }

    @Test void endsEverySessionIncludingThisOneAndClearsCookie() throws Exception {
        String phone = jwt.generateToken(user), laptop = jwt.generateToken(user);
        assertEquals(200, filterStatus(phone));

        mvc.perform(post("/users/me/logout-all").principal(new UsernamePasswordAuthenticationToken(EMAIL, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Bütün cihazlardaki oturumların kapatıldı."))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));

        assertEquals(1, user.getTokenVersion());
        verify(users).save(user);
        assertEquals(401, filterStatus(phone));
        assertEquals(401, filterStatus(laptop));
        // Sonradan yapılan yeni giriş yeni sürümle çalışır.
        assertEquals(200, filterStatus(jwt.generateToken(user)));
    }
}
