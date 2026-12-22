package com.example.staj1.security;

import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
                // Oturum çerezi SameSite=Strict/Lax olduğu için başka sitelerden gelen isteklere eklenmez
                // (bkz. AuthCookies). Bu nedenle ayrıca CSRF token'ı kullanılmıyor.
                .csrf(csrf -> csrf.disable())

                .cors(cors -> {})

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login", "/auth/logout",
                                "/auth/forgot-password", "/auth/reset-password",
                                "/auth/verify-email", "/auth/resend-verification").permitAll()
                        .requestMatchers(HttpMethod.GET, "/city/**", "/district/**", "/price/**").permitAll()
                        .requestMatchers("/city/**", "/district/**", "/price/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/shipment/calculate-price").permitAll()
                        .requestMatchers(HttpMethod.GET, "/users/customers/**").hasAnyRole("STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/users", "/users/").hasAnyRole("STAFF", "ADMIN")
                        .requestMatchers("/reports", "/reports/**").hasRole("ADMIN")
                        .requestMatchers("/staff", "/staff/**").hasRole("ADMIN")
                        // API belgesi (Swagger) müşteriye ve personele kapalı.
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/shipment/*/accept", "/shipment/*/prepare",
                                "/shipment/*/assign-courier", "/shipment/*/deliver")
                            .hasAnyRole("STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/shipment/operations", "/shipment/operations/**")
                            .hasAnyRole("STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/shipment/couriers", "/shipment/couriers/")
                            .hasAnyRole("STAFF", "ADMIN")
                        .anyRequest().hasAnyRole("USER", "STAFF", "ADMIN")
                )

                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"message\":\"Lütfen giriş yapın.\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"message\":\"Bu işlem için yetkiniz yok.\"}");
                        })
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}