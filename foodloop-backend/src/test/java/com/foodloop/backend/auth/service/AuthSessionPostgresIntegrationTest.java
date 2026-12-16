package com.foodloop.backend.auth.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.service.PickupPostgresTestSupport;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real PostgreSQL integration tests for {@code GET /api/auth/me} and CORS headers
 * targeting {@code foodloop_test_db} when {@code -Dfoodloop.postgres.integration=true}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class AuthSessionPostgresIntegrationTest extends PickupPostgresTestSupport {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("GET /api/auth/me loads fresh PostgreSQL user & organisation verification status (ignoring stale JWT claims) and enforces CORS")
    void authMeReturnsFreshPostgresStateAndEnforcesCors() throws Exception {
        // 1. Register a PROVIDER organisation (starts PENDING) via real API
        String registerPayload = """
                {
                    "firstName": "Elena",
                    "lastName": "Green",
                    "email": "elena-pg82@greenkitchen.org",
                    "password": "StrongPassword123!",
                    "phoneNumber": "555-0101",
                    "organisationName": "Green Kitchen PG82",
                    "organisationType": "PROVIDER",
                    "organisationEmail": "org-pg82@greenkitchen.org",
                    "organisationPhone": "555-0102",
                    "registrationNumber": "REG-PG82-001",
                    "address": "42 Harvest Way",
                    "description": "Surplus catering kitchen"
                }
                """;

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(jsonPath("$.data.organisation.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.user.role").value("ORGANIZATION_ADMIN"))
                .andReturn();

        String orgId = JsonPath.read(regResult.getResponse().getContentAsString(), "$.data.organisation.id");

        // 2. Login while PENDING -> succeeds and returns JWT claiming PENDING
        String loginPayload = """
                {
                    "email": "elena-pg82@greenkitchen.org",
                    "password": "StrongPassword123!"
                }
                """;
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organisationVerificationStatus").value("PENDING"))
                .andReturn();

        String jwt = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.data.token");
        assertNotNull(jwt);

        // 3. PENDING provider retrieves /api/auth/me -> 200 OK
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(jsonPath("$.data.user.email").value("elena-pg82@greenkitchen.org"))
                .andExpect(jsonPath("$.data.organisation.type").value("PROVIDER"))
                .andExpect(jsonPath("$.data.organisationVerificationStatus").value("PENDING"));

        // 4. Verify NGO user + spoofing attempt via query param cannot read another user's profile
        Organisation pendingNgo = saveOrganisation(
                "NGO PG82", OrganisationType.NGO, "ngo-pg82@charity.org",
                "REG-NGO-PG82", OrganisationVerificationStatus.PENDING
        );
        User ngoMember = userRepository.saveAndFlush(new User(
                "Sam", "Helper", "sam-pg82@charity.org", passwordEncoder.encode("Pass12345!"),
                "555-0202", UserRole.ORGANIZATION_MEMBER, UserStatus.ACTIVE, pendingNgo
        ));
        String ngoJwt = jwtService.generateToken(CustomUserDetails.fromUser(ngoMember));

        mockMvc.perform(get("/api/auth/me")
                        .param("userId", UUID.randomUUID().toString())
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.id").value(ngoMember.getId().toString()))
                .andExpect(jsonPath("$.data.user.role").value("ORGANIZATION_MEMBER"))
                .andExpect(jsonPath("$.data.organisation.type").value("NGO"))
                .andExpect(jsonPath("$.data.organisationVerificationStatus").value("PENDING"));

        // 5. Update provider org verification status directly in PostgreSQL -> stale JWT sees VERIFIED!
        jdbcTemplate.update(
                "UPDATE organisations SET verification_status = 'VERIFIED' WHERE id = ?",
                UUID.fromString(orgId)
        );
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organisationVerificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.organisation.verificationStatus").value("VERIFIED"));

        // 6. Lock NGO member in PostgreSQL -> previously issued JWT immediately rejected with 401
        jdbcTemplate.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", ngoMember.getId());
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + ngoJwt))
                .andExpect(status().isUnauthorized());

        // 7. PLATFORM_ADMIN receives profile with organisation fields omitted
        User admin = saveUser(null, "admin-pg82@foodloop.org", UserRole.PLATFORM_ADMIN);
        String adminJwt = jwtService.generateToken(CustomUserDetails.fromUser(admin));
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("PLATFORM_ADMIN"))
                .andExpect(jsonPath("$.data.organisation").doesNotExist())
                .andExpect(jsonPath("$.data.organisationVerificationStatus").doesNotExist());

        // 8. CORS preflight checks in full security stack
        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Authorization")));

        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "https://untrusted.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    @DisplayName("PostgreSQL auth hardening: normalization, 72-byte UTF-8 limit, duplicate conflict 409 without leakage, and concurrent race handling")
    void authHardeningAndConcurrentRegistrationInPostgres() throws Exception {
        String okMultibyte72 = "\u20AC".repeat(24);
        String overMultibyte75 = "\u20AC".repeat(25);

        // 1. Register with whitespace-padded mixed-case email/org email/reg num + 72-byte multibyte password
        String normalizedRegisterJson = """
                {
                    "firstName": "Case",
                    "lastName": "Tester",
                    "email": "  Case.User@Kitchen.ORG  ",
                    "password": "%s",
                    "organisationName": "Case Kitchen",
                    "organisationType": "PROVIDER",
                    "organisationEmail": "  Case.Org@Kitchen.ORG  ",
                    "registrationNumber": "  reg-875b-01  "
                }
                """.formatted(okMultibyte72);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(normalizedRegisterJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.email").value("case.user@kitchen.org"))
                .andExpect(jsonPath("$.data.organisation.email").value("case.org@kitchen.org"))
                .andExpect(jsonPath("$.data.organisation.registrationNumber").value("REG-875B-01"));

        // 2. Login succeeds with differently-cased & padded email
        String caseLoginJson = """
                {
                    "email": "  CASE.USER@kitchen.org  ",
                    "password": "%s"
                }
                """.formatted(okMultibyte72);
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(caseLoginJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value("case.user@kitchen.org"));

        // 3. Over-72 byte login fails cleanly as 401 (not 400/500)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "case.user@kitchen.org",
                                    "password": "%s"
                                }
                                """.formatted(overMultibyte75)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        // 4. Duplicate normalized email & registration number return 409 without leaking raw values or constraint names
        MvcResult dupEmailRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "firstName": "Other",
                                    "lastName": "User",
                                    "email": "CASE.USER@KITCHEN.ORG",
                                    "password": "Password123!",
                                    "organisationName": "Another Org",
                                    "organisationType": "NGO",
                                    "organisationEmail": "other@ngo.org",
                                    "registrationNumber": "REG-OTHER-999"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();
        String dupEmailBody = dupEmailRes.getResponse().getContentAsString();
        assertFalse(dupEmailBody.contains("case.user@kitchen.org"));
        assertFalse(dupEmailBody.contains("uk_users_email"));

        MvcResult dupRegRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "firstName": "Other",
                                    "lastName": "User",
                                    "email": "fresh.user@ngo.org",
                                    "password": "Password123!",
                                    "organisationName": "Another Org",
                                    "organisationType": "NGO",
                                    "organisationEmail": "other2@ngo.org",
                                    "registrationNumber": "REG-875B-01"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();
        String dupRegBody = dupRegRes.getResponse().getContentAsString();
        assertFalse(dupRegBody.contains("REG-875B-01"));
        assertFalse(dupRegBody.contains("uk_organisations_reg_num"));

        // 5. Concurrent duplicate registrations via HTTP /api/auth/register never return 500 and roll back cleanly
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<Integer> registerRaceA = () -> {
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            return mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                        "firstName": "Race",
                                        "lastName": "One",
                                        "email": "race-dup@kitchen.org",
                                        "password": "StrongPassword123!",
                                        "organisationName": "Race Org One",
                                        "organisationType": "PROVIDER",
                                        "organisationEmail": "race-org-1@kitchen.org",
                                        "registrationNumber": "REG-RACE-1"
                                    }
                                    """))
                    .andReturn().getResponse().getStatus();
        };

        Callable<Integer> registerRaceB = () -> {
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            return mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                        "firstName": "Race",
                                        "lastName": "Two",
                                        "email": "  RACE-DUP@KITCHEN.ORG ",
                                        "password": "StrongPassword123!",
                                        "organisationName": "Race Org Two",
                                        "organisationType": "PROVIDER",
                                        "organisationEmail": "race-org-2@kitchen.org",
                                        "registrationNumber": "REG-RACE-2"
                                    }
                                    """))
                    .andReturn().getResponse().getStatus();
        };

        Future<Integer> statusA = executor.submit(registerRaceA);
        Future<Integer> statusB = executor.submit(registerRaceB);
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = List.of(statusA.get(15, TimeUnit.SECONDS), statusB.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();
        assertTrue(statuses.contains(201), "Exactly one concurrent registration must succeed: " + statuses);
        assertTrue(statuses.contains(409), "Losing concurrent registration must return 409 Conflict, never 500: " + statuses);

        assertEquals(1L, userRepository.findAll().stream()
                .filter(u -> "race-dup@kitchen.org".equals(u.getEmail()))
                .count());
        long raceOrgsPersisted = organisationRepository.findAll().stream()
                .filter(o -> "REG-RACE-1".equals(o.getRegistrationNumber()) || "REG-RACE-2".equals(o.getRegistrationNumber()))
                .count();
        assertEquals(1L, raceOrgsPersisted, "Losing concurrent registration must roll back its Organisation save cleanly");

        // 6. Real PostgreSQL constraint violation from direct DB duplicate triggers DataIntegrityViolationException with uk_users_email
        Organisation extraOrg = saveOrganisation("Extra Org", OrganisationType.NGO, "extra-org@foodloop.local", "REG-EXTRA-1", OrganisationVerificationStatus.PENDING);
        DataIntegrityViolationException realDbViolation = assertThrows(DataIntegrityViolationException.class, () ->
                requiresNewTx().executeWithoutResult(status -> userRepository.saveAndFlush(new User(
                        "Dup", "User", "race-dup@kitchen.org", passwordEncoder.encode("StrongPassword123!"),
                        null, UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, extraOrg
                ))));
        assertNotNull(realDbViolation.getCause());
    }
}
