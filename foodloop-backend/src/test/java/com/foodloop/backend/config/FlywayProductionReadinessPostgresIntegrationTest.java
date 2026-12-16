package com.foodloop.backend.config;

import com.foodloop.backend.FoodloopBackendApplication;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Flyway migrations, Hibernate schema validation (ddl-auto=validate),
 * partial unique indexes, production profile boot with open-in-view=false,
 * and database-aware health/readiness probes strictly against an isolated schema
 * inside {@code foodloop_test_db} when {@code -Dfoodloop.postgres.integration=true}.
 */
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class FlywayProductionReadinessPostgresIntegrationTest {

    private static final String TEST_DB_BASE_URL = "jdbc:postgresql://localhost:5432/foodloop_test_db";
    private static final String TEST_DB_USER = "postgres";
    private static final String ISOLATED_SCHEMA = "foodloop_flyway_verify";
    private static final String TEST_JWT_SECRET = "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @FunctionalInterface
    private interface SchemaWork {
        void execute(Connection conn, String schemaUrl, String dbPassword) throws Exception;
    }

    private void withIsolatedTestSchema(SchemaWork work) throws Exception {
        String dbPassword = resolveDbPassword();
        String schemaUrl = TEST_DB_BASE_URL + "?currentSchema=" + ISOLATED_SCHEMA;

        try (Connection adminConn = DriverManager.getConnection(TEST_DB_BASE_URL, TEST_DB_USER, dbPassword)) {
            assertTargetDatabaseIsPgTest(adminConn);
            try (Statement st = adminConn.createStatement()) {
                st.execute("DROP SCHEMA IF EXISTS " + ISOLATED_SCHEMA + " CASCADE");
                st.execute("CREATE SCHEMA " + ISOLATED_SCHEMA);
            }

            try (Connection schemaConn = DriverManager.getConnection(schemaUrl, TEST_DB_USER, dbPassword)) {
                assertTargetDatabaseIsPgTest(schemaConn);
                work.execute(schemaConn, schemaUrl, dbPassword);
            } finally {
                try (Statement cleanup = adminConn.createStatement()) {
                    cleanup.execute("DROP SCHEMA IF EXISTS " + ISOLATED_SCHEMA + " CASCADE");
                }
            }
        }
    }

    private void assertTargetDatabaseIsPgTest(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT current_database()")) {
            assertTrue(rs.next());
            assertEquals(
                    "foodloop_test_db",
                    rs.getString(1),
                    "Flyway verification tests must run ONLY against foodloop_test_db"
            );
        }
    }

    @Test
    @DisplayName("Fresh Flyway V1+V2 migration boots prod profile with ddl-auto=validate, open-in-view=false, and DB-aware health probes")
    void freshFlywayMigrationAndProdContextBootAndProbesWork() throws Exception {
        withIsolatedTestSchema((conn, schemaUrl, dbPassword) -> {
            try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(FoodloopBackendApplication.class)
                    .web(WebApplicationType.SERVLET)
                    .profiles("prod")
                    .run(
                            "--server.port=0",
                            "--DB_URL=" + schemaUrl,
                            "--DB_USERNAME=" + TEST_DB_USER,
                            "--DB_PASSWORD=" + dbPassword,
                            "--FOODLOOP_JWT_SECRET=" + TEST_JWT_SECRET,
                            "--FOODLOOP_CORS_ALLOWED_ORIGINS=https://app.foodloop.org",
                            "--spring.flyway.schemas=" + ISOLATED_SCHEMA,
                            "--spring.jpa.properties.hibernate.default_schema=" + ISOLATED_SCHEMA
                    )) {

                int port = Integer.parseInt(ctx.getEnvironment().getProperty("local.server.port"));
                String baseUrl = "http://localhost:" + port;
                HttpClient client = HttpClient.newHttpClient();

                // Verify Flyway history V1 and V2 applied
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT version, success FROM " + ISOLATED_SCHEMA + ".flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank"
                );
                     ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("1", rs.getString("version"));
                    assertTrue(rs.getBoolean("success"));
                    assertTrue(rs.next());
                    assertEquals("2", rs.getString("version"));
                    assertTrue(rs.getBoolean("success"));
                    assertFalse(rs.next());
                }

                // Verify V2 partial unique indexes exist in isolated schema
                for (String indexName : List.of("uk_donation_requests_active_ngo", "uk_pickups_active_request")) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT count(*) FROM pg_indexes WHERE schemaname = ? AND indexname = ?"
                    )) {
                        ps.setString(1, ISOLATED_SCHEMA);
                        ps.setString(2, indexName);
                        try (ResultSet rs = ps.executeQuery()) {
                            assertTrue(rs.next());
                            assertEquals(1, rs.getInt(1), "Expected index " + indexName);
                        }
                    }
                }

                // Public /api/health returns 200 UP with minimal payload
                HttpResponse<String> apiHealth = client.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/api/health")).GET().build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(200, apiHealth.statusCode());
                JsonNode apiHealthJson = OBJECT_MAPPER.readTree(apiHealth.body());
                assertTrue(apiHealthJson.get("success").asBoolean());
                assertEquals("UP", apiHealthJson.get("data").get("status").asText());

                // Public Actuator health & probes return 200 UP without details/components leakage
                for (String probe : List.of("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")) {
                    HttpResponse<String> probeResp = client.send(
                            HttpRequest.newBuilder(URI.create(baseUrl + probe)).GET().build(),
                            HttpResponse.BodyHandlers.ofString()
                    );
                    assertEquals(200, probeResp.statusCode(), "Expected 200 for " + probe);
                    assertEquals("UP", OBJECT_MAPPER.readTree(probeResp.body()).get("status").asText());
                    assertFalse(probeResp.body().contains("details"), "Health details must stay hidden");
                    assertFalse(probeResp.body().contains("components"), "Health components must stay hidden");
                    assertFalse(probeResp.body().contains("foodloop_test_db"), "Database name must not leak");
                }

                // Sensitive Actuator paths remain protected / unexposed
                for (String restricted : List.of("/actuator/env", "/actuator/beans")) {
                    HttpResponse<String> restrictedResp = client.send(
                            HttpRequest.newBuilder(URI.create(baseUrl + restricted)).GET().build(),
                            HttpResponse.BodyHandlers.ofString()
                    );
                    assertEquals(401, restrictedResp.statusCode(), "Expected 401 for " + restricted);
                }

                // Smoke test register + login + /api/auth/me under open-in-view=false
                String registerBody = OBJECT_MAPPER.writeValueAsString(Map.of(
                        "organisationName", "Prod Probe Org",
                        "organisationType", "PROVIDER",
                        "organisationEmail", "org@probe.local",
                        "registrationNumber", "REG-PROBE-001",
                        "firstName", "Pat",
                        "lastName", "Chef",
                        "email", "pat@probe.local",
                        "password", "StrongPass123!"
                ));
                HttpResponse<String> regResp = client.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/api/auth/register"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(registerBody))
                                .build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(201, regResp.statusCode());

                String loginBody = OBJECT_MAPPER.writeValueAsString(Map.of(
                        "email", "pat@probe.local",
                        "password", "StrongPass123!"
                ));
                HttpResponse<String> loginResp = client.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/api/auth/login"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(loginBody))
                                .build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(200, loginResp.statusCode());
                String jwt = OBJECT_MAPPER.readTree(loginResp.body()).get("data").get("token").asText();
                assertNotNull(jwt);

                HttpResponse<String> meResp = client.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/api/auth/me"))
                                .header("Authorization", "Bearer " + jwt)
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(200, meResp.statusCode());
                JsonNode meJson = OBJECT_MAPPER.readTree(meResp.body()).get("data");
                assertEquals("pat@probe.local", meJson.get("user").get("email").asText());
                assertEquals("Prod Probe Org", meJson.get("organisation").get("name").asText());
            }
        });
    }

    @Test
    @DisplayName("V2 partial unique indexes block duplicate active requests and pickups while permitting historical replacements")
    void partialUniqueIndexesEnforceWorkflowInvariantsAndAllowHistoricalReplacements() throws Exception {
        withIsolatedTestSchema((conn, schemaUrl, dbPassword) -> {
            Flyway flyway = Flyway.configure()
                    .dataSource(schemaUrl, TEST_DB_USER, dbPassword)
                    .schemas(ISOLATED_SCHEMA)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(false)
                    .validateOnMigrate(true)
                    .load();
            flyway.migrate();
            flyway.validate();

            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            Timestamp expiry = Timestamp.valueOf(LocalDateTime.now().plusHours(6));
            UUID providerId = UUID.randomUUID();
            UUID ngoId = UUID.randomUUID();
            UUID donationId = UUID.randomUUID();

            insertOrg(conn, providerId, "Provider V2", "PROVIDER", "prov-v2@foodloop.local", "REG-P-V2", now);
            insertOrg(conn, ngoId, "NGO V2", "NGO", "ngo-v2@foodloop.local", "REG-N-V2", now);
            insertDonation(conn, donationId, providerId, now, expiry);

            // 1. Active donation_requests uniqueness (PENDING, APPROVED)
            UUID req1 = UUID.randomUUID();
            insertDonationRequest(conn, req1, donationId, ngoId, "PENDING", now);

            SQLException dupPendingEx = assertThrows(
                    SQLException.class,
                    () -> insertDonationRequest(conn, UUID.randomUUID(), donationId, ngoId, "PENDING", now)
            );
            assertEquals("23505", dupPendingEx.getSQLState());
            assertTrue(dupPendingEx.getMessage().contains("uk_donation_requests_active_ngo"));

            updateRequestStatus(conn, req1, "APPROVED");
            SQLException dupWhileApprovedEx = assertThrows(
                    SQLException.class,
                    () -> insertDonationRequest(conn, UUID.randomUUID(), donationId, ngoId, "PENDING", now)
            );
            assertEquals("23505", dupWhileApprovedEx.getSQLState());

            // REJECTED and CANCELLED requests allow new replacement request for same (donation, ngo)
            updateRequestStatus(conn, req1, "CANCELLED");
            UUID req2 = UUID.randomUUID();
            insertDonationRequest(conn, req2, donationId, ngoId, "PENDING", now);
            updateRequestStatus(conn, req2, "REJECTED");
            UUID req3 = UUID.randomUUID();
            insertDonationRequest(conn, req3, donationId, ngoId, "APPROVED", now);

            // 2. Active/blocking pickups uniqueness (SCHEDULED, CONFIRMED, IN_PROGRESS, COMPLETED)
            UUID pickup1 = UUID.randomUUID();
            insertPickup(conn, pickup1, req3, "SCHEDULED", expiry, now);

            SQLException dupPickupEx = assertThrows(
                    SQLException.class,
                    () -> insertPickup(conn, UUID.randomUUID(), req3, "SCHEDULED", expiry, now)
            );
            assertEquals("23505", dupPickupEx.getSQLState());
            assertTrue(dupPickupEx.getMessage().contains("uk_pickups_active_request"));

            // CANCELLED and FAILED allow replacement pickups
            updatePickupStatus(conn, pickup1, "CANCELLED");
            UUID pickup2 = UUID.randomUUID();
            insertPickup(conn, pickup2, req3, "CONFIRMED", expiry, now);

            updatePickupStatus(conn, pickup2, "FAILED");
            UUID pickup3 = UUID.randomUUID();
            insertPickup(conn, pickup3, req3, "COMPLETED", expiry, now);

            // COMPLETED permanently blocks replacement pickup
            SQLException blockedAfterCompleted = assertThrows(
                    SQLException.class,
                    () -> insertPickup(conn, UUID.randomUUID(), req3, "SCHEDULED", expiry, now)
            );
            assertEquals("23505", blockedAfterCompleted.getSQLState());
            assertTrue(blockedAfterCompleted.getMessage().contains("uk_pickups_active_request"));
        });
    }

    @Test
    @DisplayName("Existing pre-Flyway schema fails automatic baseline-on-migrate=false and succeeds after controlled manual baseline")
    void manualBaselineAdoptionOnExistingPopulatedSchemaSucceedsWhileAutoBaselineIsBlocked() throws Exception {
        withIsolatedTestSchema((conn, schemaUrl, dbPassword) -> {
            // Simulate an existing database previously created by Hibernate without Flyway
            String v1Sql = new String(
                    new ClassPathResource("db/migration/V1__baseline_schema.sql").getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            );
            try (Statement st = conn.createStatement()) {
                st.execute(v1Sql);
            }
            UUID existingOrgId = UUID.randomUUID();
            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            insertOrg(conn, existingOrgId, "Legacy Pre-Flyway Org", "PROVIDER", "legacy@foodloop.local", "REG-LEGACY", now);

            Flyway strictFlyway = Flyway.configure()
                    .dataSource(schemaUrl, TEST_DB_USER, dbPassword)
                    .schemas(ISOLATED_SCHEMA)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(false)
                    .validateOnMigrate(true)
                    .baselineVersion("1")
                    .load();

            // Production safety: non-empty schema without schema history must NOT silently auto-baseline
            assertThrows(FlywayException.class, strictFlyway::migrate);

            // Controlled operator procedure: explicit baseline at V1 then migrate V2
            strictFlyway.baseline();
            strictFlyway.migrate();
            strictFlyway.validate();

            // Verify existing data intact and V2 index applied
            try (PreparedStatement ps = conn.prepareStatement("SELECT name FROM organisations WHERE id = ?")) {
                ps.setObject(1, existingOrgId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("Legacy Pre-Flyway Org", rs.getString(1));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM pg_indexes WHERE schemaname = ? AND indexname = 'uk_pickups_active_request'"
            )) {
                ps.setString(1, ISOLATED_SCHEMA);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(1, rs.getInt(1));
                }
            }
        });
    }

    private void insertOrg(Connection conn, UUID id, String name, String type, String email, String regNum, Timestamp now)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO organisations (id, created_at, updated_at, name, type, email, registration_number, verification_status, version) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'VERIFIED', 0)"
        )) {
            ps.setObject(1, id);
            ps.setTimestamp(2, now);
            ps.setTimestamp(3, now);
            ps.setString(4, name);
            ps.setString(5, type);
            ps.setString(6, email);
            ps.setString(7, regNum);
            ps.executeUpdate();
        }
    }

    private void insertDonation(Connection conn, UUID id, UUID providerId, Timestamp now, Timestamp expiry)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO food_donations (id, created_at, updated_at, title, food_category, quantity, quantity_unit, "
                        + "prepared_at, available_until, food_safety_confirmed, pickup_address, status, provider_organisation_id, version) "
                        + "VALUES (?, ?, ?, 'Hot Meals', 'COOKED_MEALS', 20.00, 'PORTIONS', ?, ?, true, '100 Main St', 'AVAILABLE', ?, 0)"
        )) {
            ps.setObject(1, id);
            ps.setTimestamp(2, now);
            ps.setTimestamp(3, now);
            ps.setTimestamp(4, now);
            ps.setTimestamp(5, expiry);
            ps.setObject(6, providerId);
            ps.executeUpdate();
        }
    }

    private void insertDonationRequest(Connection conn, UUID id, UUID donationId, UUID ngoId, String status, Timestamp now)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO donation_requests (id, created_at, updated_at, food_donation_id, ngo_organisation_id, "
                        + "requested_quantity, quantity_unit, status, version) "
                        + "VALUES (?, ?, ?, ?, ?, 5.00, 'PORTIONS', ?, 0)"
        )) {
            ps.setObject(1, id);
            ps.setTimestamp(2, now);
            ps.setTimestamp(3, now);
            ps.setObject(4, donationId);
            ps.setObject(5, ngoId);
            ps.setString(6, status);
            ps.executeUpdate();
        }
    }

    private void updateRequestStatus(Connection conn, UUID id, String status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE donation_requests SET status = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setObject(2, id);
            ps.executeUpdate();
        }
    }

    private void insertPickup(Connection conn, UUID id, UUID requestId, String status, Timestamp scheduledAt, Timestamp now)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO pickups (id, created_at, updated_at, donation_request_id, scheduled_pickup_at, "
                        + "collection_address, status, version) VALUES (?, ?, ?, ?, ?, '200 Pickup Ave', ?, 0)"
        )) {
            ps.setObject(1, id);
            ps.setTimestamp(2, now);
            ps.setTimestamp(3, now);
            ps.setObject(4, requestId);
            ps.setTimestamp(5, scheduledAt);
            ps.setString(6, status);
            ps.executeUpdate();
        }
    }

    private void updatePickupStatus(Connection conn, UUID id, String status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE pickups SET status = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setObject(2, id);
            ps.executeUpdate();
        }
    }

    private static String resolveDbPassword() {
        String envPassword = System.getenv("DB_PASSWORD");
        if (envPassword != null && !envPassword.isBlank()) {
            return envPassword.trim();
        }
        String propPassword = System.getProperty("DB_PASSWORD");
        if (propPassword != null && !propPassword.isBlank()) {
            return propPassword.trim();
        }
        for (Path candidate : List.of(Path.of(".env"), Path.of("foodloop-backend/.env"))) {
            if (Files.isRegularFile(candidate)) {
                try {
                    for (String line : Files.readAllLines(candidate)) {
                        String trimmed = line.trim();
                        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                            continue;
                        }
                        String[] parts = trimmed.split("=", 2);
                        if (parts.length == 2 && "DB_PASSWORD".equals(parts[0].trim())) {
                            String value = parts[1].trim();
                            if (!value.isBlank()) {
                                return value;
                            }
                        }
                    }
                } catch (IOException ex) {
                    throw new IllegalStateException("Failed to read DB_PASSWORD from local .env file", ex);
                }
            }
        }
        throw new IllegalStateException(
                "DB_PASSWORD must be provided via environment variable, JVM system property, or .env when foodloop.postgres.integration=true"
        );
    }
}
