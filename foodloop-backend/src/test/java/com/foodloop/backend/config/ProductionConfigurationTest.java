package com.foodloop.backend.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionConfigurationTest {

    @Test
    @DisplayName("Main and production properties enforce validate DDL, disabled OSIV, disabled SQL logging, Flyway, and minimal Actuator exposure")
    void mainAndProdPropertiesEnforceProductionDefaults() throws IOException {
        Properties base = loadResourceProperties("src/main/resources/application.properties");
        Properties prod = loadResourceProperties("src/main/resources/application-prod.properties");

        for (Properties props : new Properties[]{base, prod}) {
            assertEquals("validate", props.getProperty("spring.jpa.hibernate.ddl-auto"));
            assertEquals("false", props.getProperty("spring.jpa.open-in-view"));
            assertEquals("false", props.getProperty("spring.jpa.show-sql"));
            assertEquals("false", props.getProperty("spring.jpa.properties.hibernate.format_sql"));

            assertEquals("true", props.getProperty("spring.flyway.enabled"));
            assertEquals("false", props.getProperty("spring.flyway.baseline-on-migrate"));
            assertEquals("true", props.getProperty("spring.flyway.validate-on-migrate"));

            assertEquals("health", props.getProperty("management.endpoints.web.exposure.include"));
            assertEquals("true", props.getProperty("management.endpoint.health.probes.enabled"));
            assertEquals("never", props.getProperty("management.endpoint.health.show-details"));
            assertEquals("never", props.getProperty("management.endpoint.health.show-components"));
            assertEquals("readinessState,db", props.getProperty("management.endpoint.health.group.readiness.include"));
            assertEquals("livenessState", props.getProperty("management.endpoint.health.group.liveness.include"));
            assertEquals("false", props.getProperty("management.health.diskspace.enabled"));

            assertEquals("${DB_URL}", props.getProperty("spring.datasource.url"));
            assertEquals("${DB_USERNAME}", props.getProperty("spring.datasource.username"));
            assertEquals("${DB_PASSWORD}", props.getProperty("spring.datasource.password"));
            assertEquals("${FOODLOOP_JWT_SECRET}", props.getProperty("foodloop.jwt.secret"));
        }

        // Production must also forbid localhost CORS fallback
        assertEquals("${FOODLOOP_CORS_ALLOWED_ORIGINS}", prod.getProperty("foodloop.cors.allowed-origins"));
    }

    @Test
    @DisplayName("Test properties isolate default datasource to foodloop_test_db and never target development foodloop_db")
    void testPropertiesTargetOnlyTestDatabase() throws IOException {
        Properties testProps = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        Properties pgTestProps = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-pgtest.properties"));

        assertTrue(testProps.getProperty("spring.datasource.url").endsWith("/foodloop_test_db"));
        assertTrue(pgTestProps.getProperty("spring.datasource.url").endsWith("/foodloop_test_db"));
        assertEquals("false", testProps.getProperty("spring.jpa.open-in-view"));
        assertEquals("false", pgTestProps.getProperty("spring.jpa.open-in-view"));
    }

    @Test
    @DisplayName("Production placeholders fail fast when required environment variables are missing")
    void productionPlaceholdersFailFastWhenMissing() throws IOException {
        Properties prod = loadResourceProperties("src/main/resources/application-prod.properties");
        MockEnvironment emptyEnv = new MockEnvironment();

        for (String key : new String[]{
                "spring.datasource.url",
                "spring.datasource.username",
                "spring.datasource.password",
                "foodloop.jwt.secret",
                "foodloop.cors.allowed-origins"
        }) {
            String rawValue = prod.getProperty(key);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> emptyEnv.resolveRequiredPlaceholders(rawValue),
                    "Expected missing env var failure for " + key
            );
        }
    }

    @Test
    @DisplayName("Flyway V1 and V2 SQL migrations exist on classpath without cascade deletes and declare partial unique indexes")
    void flywayMigrationsExistAndPreserveAuditIntegrity() throws IOException {
        ClassPathResource v1 = new ClassPathResource("db/migration/V1__baseline_schema.sql");
        ClassPathResource v2 = new ClassPathResource("db/migration/V2__add_active_workflow_partial_unique_indexes.sql");

        assertTrue(v1.exists(), "V1__baseline_schema.sql must exist");
        assertTrue(v2.exists(), "V2__add_active_workflow_partial_unique_indexes.sql must exist");

        String v1Sql = new String(v1.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String v2Sql = new String(v2.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertFalse(v1Sql.toUpperCase().contains("ON DELETE CASCADE"), "Audit integrity requires zero cascade deletes");
        for (String table : new String[]{
                "organisations", "users", "food_donations", "donation_requests",
                "pickups", "pickup_verification_tokens", "collection_verifications", "notifications"
        }) {
            assertTrue(v1Sql.contains("CREATE TABLE " + table), "Missing table in V1: " + table);
        }

        assertTrue(v2Sql.contains("uk_donation_requests_active_ngo"));
        assertTrue(v2Sql.contains("WHERE status IN ('PENDING', 'APPROVED')"));
        assertTrue(v2Sql.contains("uk_pickups_active_request"));
        assertTrue(v2Sql.contains("WHERE status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED')"));
    }

    private Properties loadResourceProperties(String relativePath) throws IOException {
        Path direct = Path.of(relativePath);
        if (Files.isRegularFile(direct)) {
            return PropertiesLoaderUtils.loadProperties(new FileSystemResource(direct));
        }
        Path nested = Path.of("foodloop-backend").resolve(relativePath);
        if (Files.isRegularFile(nested)) {
            return PropertiesLoaderUtils.loadProperties(new FileSystemResource(nested));
        }
        throw new IOException("Could not locate property file: " + relativePath);
    }
}
