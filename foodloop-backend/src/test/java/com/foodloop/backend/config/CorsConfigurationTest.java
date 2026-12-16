package com.foodloop.backend.config;

import com.foodloop.backend.auth.security.CustomUserDetailsService;
import com.foodloop.backend.auth.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import javax.sql.DataSource;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(com.foodloop.backend.HealthController.class)
@Import({SecurityConfig.class, com.foodloop.backend.auth.security.JwtAuthenticationFilter.class})
@TestPropertySource(properties = "foodloop.cors.allowed-origins=https://app.foodloop.org, https://admin.foodloop.org")
class CorsConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CorsConfigurationSource corsConfigurationSource;

    @MockitoBean
    private DataSource dataSource;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    @DisplayName("Multiple explicitly configured origins override default localhost origin")
    void multipleConfiguredOriginsOverrideDefault() throws Exception {
        MockHttpServletRequest apiRequest = new MockHttpServletRequest("GET", "/api/auth/me");
        CorsConfiguration config = corsConfigurationSource.getCorsConfiguration(apiRequest);
        assertNotNull(config);
        assertEquals(List.of("https://app.foodloop.org", "https://admin.foodloop.org"), config.getAllowedOrigins());
        assertEquals(Boolean.FALSE, config.getAllowCredentials());

        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "https://app.foodloop.org")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://app.foodloop.org"))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Authorization")));

        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "https://admin.foodloop.org")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://admin.foodloop.org"));

        // Overridden default origin is no longer allowed
        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    @DisplayName("Wildcard and empty CORS origins are rejected")
    void wildcardAndEmptyOriginsAreRejected() {
        SecurityConfig securityConfig = new SecurityConfig(null, mock(CustomUserDetailsService.class));

        assertThrows(IllegalStateException.class,
                () -> securityConfig.corsConfigurationSource(List.of("*")));
        assertThrows(IllegalStateException.class,
                () -> securityConfig.corsConfigurationSource(List.of("https://*.foodloop.org")));
        assertThrows(IllegalStateException.class,
                () -> securityConfig.corsConfigurationSource(List.of("   ")));
        assertThrows(IllegalStateException.class,
                () -> securityConfig.corsConfigurationSource(null));
    }
}
