package com.foodloop.backend.auth.security;

import com.foodloop.backend.HealthController;
import com.foodloop.backend.auth.controller.AuthController;
import com.foodloop.backend.auth.service.AuthService;
import com.foodloop.backend.config.SecurityConfig;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Collections;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {HealthController.class, AuthController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class SecurityAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private DataSource dataSource;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @BeforeEach
    void setUpHealthyDataSource() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement("SELECT 1")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
    }

    // --- Public endpoint tests (Strictly POST register, POST login, GET health) ---

    @Test
    @DisplayName("GET /api/health should be public (200 OK)")
    void getHealthShouldBePublic() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("POST /api/auth/register should be public (reaches controller, 400 on empty body, not 401)")
    void postRegisterShouldBePublic() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /api/auth/login should be public (reaches controller, 400 on empty body, not 401)")
    void postLoginShouldBePublic() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // --- Non-public endpoints and methods must return 401 Unauthorized ---

    @Test
    @DisplayName("POST /api/health must require authentication (401 Unauthorized)")
    void postHealthRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/health"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized: Authentication required"));
    }

    @Test
    @DisplayName("GET /api/health/sub-path must require authentication (401 Unauthorized)")
    void subHealthPathRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/health/sub-path"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/auth/register must require authentication (401 Unauthorized)")
    void getRegisterRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/auth/register"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/auth/login must require authentication (401 Unauthorized)")
    void getLoginRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/auth/future-endpoint must require authentication by default (401 Unauthorized)")
    void futureAuthEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/auth/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("Unauthenticated request to protected endpoint should return 401 Unauthorized")
    void protectedEndpointShouldReturn401WhenNoToken() throws Exception {
        mockMvc.perform(get("/api/protected-resource"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized: Authentication required"));
    }

    // --- JWT validation and rejection tests (invalid and expired tokens return HTTP 401) ---

    @Test
    @DisplayName("Protected endpoint must return 401 when token has invalid signature")
    void protectedEndpointShouldReturn401OnSignatureFailure() throws Exception {
        when(jwtService.extractUsername("tampered.signature.token"))
                .thenThrow(new SignatureException("JWT signature does not match"));

        mockMvc.perform(get("/api/protected-resource")
                        .header("Authorization", "Bearer tampered.signature.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized: Authentication required"));
    }

    @Test
    @DisplayName("Protected endpoint must return 401 when token is expired")
    void protectedEndpointShouldReturn401OnExpiredToken() throws Exception {
        when(jwtService.extractUsername("expired.jwt.token"))
                .thenThrow(new ExpiredJwtException(null, null, "JWT expired"));

        mockMvc.perform(get("/api/protected-resource")
                        .header("Authorization", "Bearer expired.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized: Authentication required"));
    }

    @Test
    @DisplayName("Protected endpoint must return 401 when token is invalid for loaded user")
    void protectedEndpointShouldReturn401WhenTokenInvalidForUser() throws Exception {
        when(jwtService.extractUsername("valid-format.token")).thenReturn("user@example.com");
        when(customUserDetailsService.loadUserByUsername("user@example.com")).thenReturn(
                new CustomUserDetails(
                        UUID.randomUUID(),
                        "user@example.com",
                        "pwd",
                        UserRole.ORGANIZATION_ADMIN,
                        UserStatus.ACTIVE,
                        null,
                        null,
                        null,
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
                )
        );
        when(jwtService.isTokenValid(eq("valid-format.token"), any())).thenReturn(false);

        mockMvc.perform(get("/api/protected-resource")
                        .header("Authorization", "Bearer valid-format.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("Protected endpoint must return 401 when JWT belongs to an INACTIVE user")
    void protectedEndpointShouldReturn401WhenUserIsInactive() throws Exception {
        when(jwtService.extractUsername("inactive.jwt.token")).thenReturn("inactive@example.com");
        CustomUserDetails inactiveUser = new CustomUserDetails(
                UUID.randomUUID(),
                "inactive@example.com",
                "pwd",
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.INACTIVE,
                UUID.randomUUID(),
                "Org",
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        when(customUserDetailsService.loadUserByUsername("inactive@example.com")).thenReturn(inactiveUser);
        when(jwtService.isTokenValid("inactive.jwt.token", inactiveUser)).thenReturn(true);

        mockMvc.perform(get("/api/protected-resource")
                        .header("Authorization", "Bearer inactive.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("Protected endpoint must return 401 when JWT belongs to a LOCKED user")
    void protectedEndpointShouldReturn401WhenUserIsLocked() throws Exception {
        when(jwtService.extractUsername("locked.jwt.token")).thenReturn("locked@example.com");
        CustomUserDetails lockedUser = new CustomUserDetails(
                UUID.randomUUID(),
                "locked@example.com",
                "pwd",
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.LOCKED,
                UUID.randomUUID(),
                "Org",
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        when(customUserDetailsService.loadUserByUsername("locked@example.com")).thenReturn(lockedUser);
        when(jwtService.isTokenValid("locked.jwt.token", lockedUser)).thenReturn(true);

        mockMvc.perform(get("/api/protected-resource")
                        .header("Authorization", "Bearer locked.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("GET /api/auth/me must return 401 when unauthenticated or using invalid JWT")
    void authMeRequiresValidJwt() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        when(jwtService.extractUsername("bad.jwt.token"))
                .thenThrow(new SignatureException("Invalid JWT"));
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer bad.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    // --- Development CORS validation tests ---

    @Test
    @DisplayName("Allowed origin http://localhost:5173 receives CORS headers and passes OPTIONS preflight with Authorization")
    void corsAllowsDevelopmentOriginAndPreflight() throws Exception {
        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("GET")))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("PATCH")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Authorization")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Content-Type")))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

        mockMvc.perform(get("/api/health")
                        .header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    @DisplayName("Unapproved origin is rejected by CORS policy without Access-Control-Allow-Origin header")
    void corsRejectsUnapprovedOrigin() throws Exception {
        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    @DisplayName("Security filter 401/403 and authenticated MVC 404/405 errors share consistent ApiResponse JSON shape")
    void securityAndMvcErrorsReturnConsistentApiResponse() throws Exception {
        // Filter-level 401 includes timestamp & omits null data
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unauthorized: Authentication required"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.data").doesNotExist());

        // Authenticate valid non-admin user
        String email = "member@ngo.org";
        CustomUserDetails member = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE,
                UUID.randomUUID(), "Hope NGO", null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_MEMBER"))
        );
        when(jwtService.extractUsername("member.jwt")).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(member);
        when(jwtService.isTokenValid("member.jwt", member)).thenReturn(true);

        // Filter-level 403 includes timestamp & omits null data
        mockMvc.perform(get("/api/admin/organisations")
                        .header("Authorization", "Bearer member.jwt"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied: Insufficient permissions"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.data").doesNotExist());

        // Authenticated unsupported HTTP method -> 405 Method Not Allowed
        mockMvc.perform(delete("/api/auth/me")
                        .header("Authorization", "Bearer member.jwt"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.timestamp").exists());

        // Authenticated unknown route -> 404 Not Found
        mockMvc.perform(get("/api/unknown-route")
                        .header("Authorization", "Bearer member.jwt"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Resource not found"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("Sensitive actuator paths require PLATFORM_ADMIN while public health probe paths are allowed")
    void actuatorEndpointsEnforceLeastPrivilege() throws Exception {
        // Sensitive actuator paths must reject unauthenticated callers with 401
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        // Non-admin authenticated user must be denied 403
        String email = "member@ngo.org";
        CustomUserDetails member = new CustomUserDetails(
                UUID.randomUUID(), email, "pwd", UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE,
                UUID.randomUUID(), "Hope NGO", null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_MEMBER"))
        );
        when(jwtService.extractUsername("member.jwt")).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(member);
        when(jwtService.isTokenValid("member.jwt", member)).thenReturn(true);

        mockMvc.perform(get("/actuator/env")
                        .header("Authorization", "Bearer member.jwt"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        // Public health probe paths are permitted by SecurityFilterChain (reach MVC -> 404 in WebMvcTest without Actuator web endpoints)
        for (String probePath : new String[]{"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            mockMvc.perform(get(probePath))
                    .andExpect(status().isNotFound());
        }
    }
}
