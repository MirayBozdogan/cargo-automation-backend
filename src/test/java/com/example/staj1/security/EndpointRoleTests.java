package com.example.staj1.security;

import com.example.staj1.model.User;
import com.example.staj1.repository.UserRepository;
import com.example.staj1.service.JwtService;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EndpointRoleTests {
    AnnotationConfigWebApplicationContext context;
    FilterChainProxy security;
    @Configuration @EnableWebSecurity @Import(SecurityConfig.class)
    static class TestConfig {
        @Bean org.springframework.web.cors.CorsConfigurationSource corsConfigurationSource() {
            return request -> new org.springframework.web.cors.CorsConfiguration();
        }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean JwtService jwt() { return mock(JwtService.class); }
        @Bean AuthCookies cookies() { return new AuthCookies(false, "Strict"); }
        @Bean JwtAuthenticationFilter jwtFilter(JwtService jwt, UserRepository users, AuthCookies cookies) { return new JwtAuthenticationFilter(jwt, users, cookies); }
    }
    @BeforeEach void setup() {
        context = new AnnotationConfigWebApplicationContext(); context.setServletContext(new MockServletContext());
        context.register(TestConfig.class); context.refresh();
        security = new FilterChainProxy(context.getBean(SecurityFilterChain.class));
        UserRepository users = context.getBean(UserRepository.class); JwtService jwt = context.getBean(JwtService.class);
        int id = 0;
        for (String role : new String[]{"USER", "STAFF", "ADMIN"}) {
            User user = new User(); user.setId(++id); user.setRole(role); user.setEmail(role + "@example.test");
            when(jwt.extractUserId(role)).thenReturn(id);
            when(users.findById(id)).thenReturn(Optional.of(user));
            when(jwt.isTokenValid(role, user)).thenReturn(true);
        }
    }
    @AfterEach void cleanup() { context.close(); }
    int request(String method, String path, String role) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path); request.setServletPath(path);
        if (role != null) request.addHeader("Authorization", "Bearer " + role);
        MockHttpServletResponse response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(204));
        return response.getStatus();
    }
    MockHttpServletResponse cookieRequest(String method, String path, String cookieValue) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path); request.setServletPath(path);
        request.setCookies(new jakarta.servlet.http.Cookie(AuthCookies.NAME, cookieValue));
        MockHttpServletResponse response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(204));
        return response;
    }
    @Test void sessionCookieAuthenticatesLikeBearerHeader() throws Exception {
        assertEquals(204, cookieRequest("GET", "/users/me", "USER").getStatus());
        assertEquals(403, cookieRequest("GET", "/reports/shipments", "USER").getStatus());
        assertEquals(204, cookieRequest("GET", "/reports/shipments", "ADMIN").getStatus());
    }
    @Test void invalidSessionCookieIsRejectedAndCleared() throws Exception {
        when(context.getBean(JwtService.class).extractUserId("broken")).thenThrow(new io.jsonwebtoken.MalformedJwtException("bad"));
        MockHttpServletResponse response = cookieRequest("GET", "/users/me", "broken");
        assertEquals(401, response.getStatus());
        assertTrue(response.getHeader("Set-Cookie").startsWith(AuthCookies.NAME + "=;"));
        assertTrue(response.getHeader("Set-Cookie").contains("Max-Age=0"));
    }
    @Test void staleCookieDoesNotBlockLoginRegisterOrLogout() throws Exception {
        when(context.getBean(JwtService.class).extractUserId("broken")).thenThrow(new io.jsonwebtoken.MalformedJwtException("bad"));
        for (String path : new String[]{"/auth/login", "/auth/register", "/auth/logout"})
            assertEquals(204, cookieRequest("POST", path, "broken").getStatus());
    }
    @Test void referenceReadsStayPublic() throws Exception {
        for (String path : new String[]{"/city", "/district/city/1", "/price"}) assertEquals(204, request("GET", path, null));
    }
    @Test void referenceWritesRequireAdmin() throws Exception {
        for (String path : new String[]{"/city", "/district", "/price"}) {
            for (String method : new String[]{"POST", "PUT", "DELETE"}) {
                assertEquals(401, request(method, path, null));
                assertEquals(403, request(method, path, "USER"));
                assertEquals(403, request(method, path, "STAFF"));
                assertEquals(204, request(method, path, "ADMIN"));
            }
        }
    }
    @Test void ownUserAndShipmentRoutesRequireSession() throws Exception {
        assertEquals(401, request("GET", "/users/me", null));
        assertEquals(401, request("GET", "/shipment", null));
        for (String role : new String[]{"USER", "STAFF", "ADMIN"}) assertEquals(204, request("GET", "/users/me", role));
    }
    @Test void passwordResetRoutesArePublicEvenWithStaleCookie() throws Exception {
        when(context.getBean(JwtService.class).extractUserId("broken")).thenThrow(new io.jsonwebtoken.MalformedJwtException("bad"));
        for (String path : new String[]{"/auth/forgot-password", "/auth/reset-password"}) {
            assertEquals(204, request("POST", path, null));
            assertEquals(204, cookieRequest("POST", path, "broken").getStatus());
        }
    }
    @Test void passwordChangeRequiresSessionForEveryRole() throws Exception {
        assertEquals(401, request("PUT", "/users/me/password", null));
        for (String role : new String[]{"USER", "STAFF", "ADMIN"}) assertEquals(204, request("PUT", "/users/me/password", role));
    }
    @Test void registrationLoginAndPricePreviewRemainPublic() throws Exception {
        for (String path : new String[]{"/auth/register", "/auth/login", "/shipment/calculate-price"}) assertEquals(204, request("POST", path, null));
    }
    @Test void staffManagementRequiresAdmin() throws Exception {
        assertEquals(401, request("POST", "/staff", null));
        assertEquals(403, request("POST", "/staff", "USER"));
        assertEquals(403, request("POST", "/staff", "STAFF"));
        assertEquals(204, request("POST", "/staff", "ADMIN"));
    }
    @Test void staffUpdateAndActivityRequireAdmin() throws Exception {
        for (String[] action : new String[][]{{"PUT", "/staff/42"}, {"PATCH", "/staff/42/active"}}) {
            assertEquals(401, request(action[0], action[1], null));
            assertEquals(403, request(action[0], action[1], "USER"));
            assertEquals(403, request(action[0], action[1], "STAFF"));
            assertEquals(204, request(action[0], action[1], "ADMIN"));
        }
    }
    @Test void staffReadRoutesRequireAdmin() throws Exception {
        for (String path : new String[]{"/staff","/staff/42"}) {
            assertEquals(401,request("GET",path,null)); assertEquals(403,request("GET",path,"USER"));
            assertEquals(403,request("GET",path,"STAFF")); assertEquals(204,request("GET",path,"ADMIN"));
        }
    }
    @Test void customerListRequiresStaffOrAdmin() throws Exception {
        assertEquals(401,request("GET","/users",null)); assertEquals(403,request("GET","/users","USER"));
        assertEquals(204,request("GET","/users","STAFF")); assertEquals(204,request("GET","/users","ADMIN"));
    }
    @Test void selectedCustomerDetailRequiresStaffOrAdmin() throws Exception {
        assertEquals(401,request("GET","/users/customers/42",null)); assertEquals(403,request("GET","/users/customers/42","USER"));
        assertEquals(204,request("GET","/users/customers/42","STAFF")); assertEquals(204,request("GET","/users/customers/42","ADMIN"));
    }
    @Test void shipmentActionsRequireStaffOrAdmin() throws Exception {
        for (String path : new String[]{"/shipment/42/accept", "/shipment/42/prepare"}) {
            assertEquals(401, request("PATCH", path, null));
            assertEquals(403, request("PATCH", path, "USER"));
            assertEquals(204, request("PATCH", path, "STAFF"));
            assertEquals(204, request("PATCH", path, "ADMIN"));
        }
    }

    @Test void operationsListRequiresStaffOrAdmin() throws Exception {
        for (String path : new String[]{"/shipment/operations", "/shipment/operations/"}) {
            assertEquals(401, request("GET", path, null));
            assertEquals(403, request("GET", path, "USER"));
            assertEquals(204, request("GET", path, "STAFF"));
            assertEquals(204, request("GET", path, "ADMIN"));
        }
    }

    @Test void operationDetailRequiresStaffOrAdmin() throws Exception {
        assertEquals(401, request("GET", "/shipment/operations/42", null));
        assertEquals(403, request("GET", "/shipment/operations/42", "USER"));
        assertEquals(204, request("GET", "/shipment/operations/42", "STAFF"));
        assertEquals(204, request("GET", "/shipment/operations/42", "ADMIN"));
    }

    @Test void courierAssignmentAndDeliveryRequireStaffOrAdmin() throws Exception {
        for (String path : new String[]{"/shipment/42/assign-courier", "/shipment/42/deliver"}) {
            assertEquals(401,request("PATCH",path,null));
            assertEquals(403,request("PATCH",path,"USER"));
            assertEquals(204,request("PATCH",path,"STAFF"));
            assertEquals(204,request("PATCH",path,"ADMIN"));
        }
    }

    @Test void courierListIsRestrictedAndTrackingRequiresSession() throws Exception {
        assertEquals(401,request("GET","/shipment/couriers",null));
        assertEquals(403,request("GET","/shipment/couriers","USER"));
        for (String role : new String[]{"STAFF","ADMIN"}) assertEquals(204,request("GET","/shipment/couriers",role));
        assertEquals(401,request("GET","/shipment/tracking/ABCDEF123456",null));
        for (String role : new String[]{"USER","STAFF","ADMIN"}) assertEquals(204,request("GET","/shipment/tracking/ABCDEF123456",role));
    }

    @Test void apiDocumentationRequiresAdmin() throws Exception {
        for (String path : new String[]{"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs",
                "/v3/api-docs.yaml", "/v3/api-docs/swagger-config"}) {
            assertEquals(401, request("GET", path, null));
            assertEquals(403, request("GET", path, "USER"));
            assertEquals(403, request("GET", path, "STAFF"));
            assertEquals(204, request("GET", path, "ADMIN"));
        }
    }

    @Test void shipmentReportRequiresAdmin() throws Exception {
        assertEquals(401, request("GET", "/reports/shipments", null));
        assertEquals(403, request("GET", "/reports/shipments", "USER"));
        assertEquals(403, request("GET", "/reports/shipments", "STAFF"));
        assertEquals(204, request("GET", "/reports/shipments", "ADMIN"));
    }
    @Test void internalErrorDispatchCanRenderOriginalErrorWithoutOpeningProtectedRequests() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
        request.setServletPath("/error"); request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);
        MockHttpServletResponse response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(500));
        assertEquals(500, response.getStatus());
        assertEquals(401, request("GET", "/error", null));
        assertEquals(401, request("GET", "/shipment", null));
    }
}
