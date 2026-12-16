package com.foodloop.backend.pickup.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.auth.security.JwtService;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.donation.service.FoodDonationService;
import com.foodloop.backend.notification.repository.NotificationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.pickup.repository.PickupRepository;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import com.foodloop.backend.user.repository.UserRepository;
import com.foodloop.backend.verification.repository.CollectionVerificationRepository;
import com.foodloop.backend.verification.repository.PickupVerificationTokenRepository;
import com.foodloop.backend.verification.service.CollectionVerificationService;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared PostgreSQL integration test support targeting exclusively {@code foodloop_test_db}
 * under the {@code pgtest} profile and opt-in property {@code foodloop.postgres.integration=true}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("pgtest")
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
public abstract class PickupPostgresTestSupport {

    @DynamicPropertySource
    static void configureTestDatabasePassword(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", PickupPostgresTestSupport::resolveDbPassword);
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

    @TestConfiguration
    static class PostgresPickupTestConfig {

        @Bean
        public RaceCoordinatorInspector raceCoordinatorInspector() {
            return new RaceCoordinatorInspector();
        }

        @Bean
        public HibernatePropertiesCustomizer pickupStatementInspectorCustomizer(RaceCoordinatorInspector inspector) {
            return hibernateProperties ->
                    hibernateProperties.put("hibernate.session_factory.statement_inspector", inspector);
        }

        @RestController
        static class OptimisticLockTestEndpointController {

            private final PickupRepository pickupRepository;
            private final TransactionTemplate transactionTemplate;

            OptimisticLockTestEndpointController(
                    PickupRepository pickupRepository,
                    TransactionTemplate transactionTemplate
            ) {
                this.pickupRepository = pickupRepository;
                this.transactionTemplate = transactionTemplate;
            }

            @PostMapping("/api/test-only/pickups/{pickupId}/stale-update")
            public void triggerStaleOptimisticLock(@PathVariable UUID pickupId) {
                TransactionTemplate requiresNew = new TransactionTemplate(transactionTemplate.getTransactionManager());
                requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

                Pickup staleEntity = CompletableFuture.supplyAsync(
                        () -> pickupRepository.findById(pickupId).orElseThrow()
                ).join();

                CompletableFuture.runAsync(() -> requiresNew.executeWithoutResult(status -> {
                    Pickup fresh = pickupRepository.findById(pickupId).orElseThrow();
                    fresh.setStatusReason("Committed newer state");
                    pickupRepository.saveAndFlush(fresh);
                })).join();

                staleEntity.setStatusReason("Stale overwrite attempt");
                pickupRepository.saveAndFlush(staleEntity);
            }
        }
    }

    public static class RaceCoordinatorInspector implements StatementInspector {
        private final List<String> statements = new CopyOnWriteArrayList<>();
        private final AtomicReference<Thread> pauseTargetThread = new AtomicReference<>();
        private final AtomicReference<Thread> insertFailTargetThread = new AtomicReference<>();
        private volatile String pauseTableToken;
        private volatile String insertFailTableToken;
        private volatile RuntimeException insertFailException;
        private volatile CountDownLatch onBeforeLockLatch;
        private volatile CountDownLatch resumeAfterPeerLatch;

        @Override
        public String inspect(String sql) {
            if (sql != null) {
                statements.add(sql);
                String lower = sql.toLowerCase(Locale.ROOT);
                String failTable = insertFailTableToken;
                if (Thread.currentThread() == insertFailTargetThread.get()
                        && failTable != null
                        && lower.startsWith("insert into " + failTable)) {
                    insertFailTargetThread.set(null);
                    RuntimeException ex = insertFailException;
                    if (ex != null) {
                        throw ex;
                    }
                }
                String tableToken = pauseTableToken;
                if (Thread.currentThread() == pauseTargetThread.get()
                        && tableToken != null
                        && lower.contains("from " + tableToken)
                        && (lower.contains("for update") || lower.contains("for no key update"))) {
                    pauseTargetThread.set(null);
                    CountDownLatch beforeLatch = onBeforeLockLatch;
                    CountDownLatch resumeLatch = resumeAfterPeerLatch;
                    if (beforeLatch != null) {
                        beforeLatch.countDown();
                    }
                    if (resumeLatch != null) {
                        try {
                            if (!resumeLatch.await(15, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Timed out waiting for peer transaction");
                            }
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Interrupted during concurrency coordination", ex);
                        }
                    }
                }
            }
            return sql;
        }

        public void armFailureOnInsertInto(Thread targetThread, String tableName, RuntimeException ex) {
            this.insertFailTableToken = tableName;
            this.insertFailException = ex;
            this.insertFailTargetThread.set(targetThread);
        }

        public void armPauseBeforeLockOnTable(
                Thread targetThread,
                String tableName,
                CountDownLatch beforeLock,
                CountDownLatch resume
        ) {
            this.pauseTableToken = tableName;
            this.onBeforeLockLatch = beforeLock;
            this.resumeAfterPeerLatch = resume;
            this.pauseTargetThread.set(targetThread);
        }

        public void reset() {
            this.pauseTargetThread.set(null);
            this.insertFailTargetThread.set(null);
            this.pauseTableToken = null;
            this.insertFailTableToken = null;
            this.insertFailException = null;
            this.onBeforeLockLatch = null;
            this.resumeAfterPeerLatch = null;
            this.statements.clear();
        }

        public List<String> getStatements() {
            return List.copyOf(statements);
        }

        public void assertCanonicalLockOrder(boolean expectPickupLock) {
            assertCanonicalLockOrder(expectPickupLock, false);
        }

        public void assertCanonicalLockOrder(boolean expectPickupLock, boolean expectTokenLock) {
            List<String> lowerSql = statements.stream()
                    .map(s -> s.toLowerCase(Locale.ROOT))
                    .toList();

            int donationLockIdx = findFirstLockIndex(lowerSql, "food_donations");
            int requestLockIdx = findFirstLockIndex(lowerSql, "donation_requests");
            assertTrue(donationLockIdx >= 0, "Expected SELECT ... FOR UPDATE on food_donations in " + lowerSql);
            assertTrue(requestLockIdx > donationLockIdx,
                    "Expected food_donations lock (" + donationLockIdx + ") before donation_requests lock ("
                            + requestLockIdx + ") in " + lowerSql);

            if (expectPickupLock) {
                int pickupLockIdx = findFirstLockIndex(lowerSql, "pickups");
                assertTrue(pickupLockIdx > requestLockIdx,
                        "Expected donation_requests lock (" + requestLockIdx + ") before pickups lock ("
                                + pickupLockIdx + ") in " + lowerSql);
                if (expectTokenLock) {
                    int tokenLockIdx = findFirstLockIndex(lowerSql, "pickup_verification_tokens");
                    assertTrue(tokenLockIdx > pickupLockIdx,
                            "Expected pickups lock (" + pickupLockIdx + ") before pickup_verification_tokens lock ("
                                    + tokenLockIdx + ") in " + lowerSql);
                }
            }
        }

        private int findFirstLockIndex(List<String> lowerSql, String tableName) {
            for (int i = 0; i < lowerSql.size(); i++) {
                String sql = lowerSql.get(i);
                if (sql.contains("from " + tableName)
                        && (sql.contains("for update") || sql.contains("for no key update"))) {
                    return i;
                }
            }
            return -1;
        }
    }

    @Autowired
    protected PickupService pickupService;

    @Autowired
    protected CollectionVerificationService collectionVerificationService;

    @Autowired
    protected FoodDonationService foodDonationService;

    @Autowired
    protected CollectionVerificationRepository collectionVerificationRepository;

    @Autowired
    protected PickupVerificationTokenRepository pickupVerificationTokenRepository;

    @Autowired
    protected PickupRepository pickupRepository;

    @Autowired
    protected DonationRequestRepository donationRequestRepository;

    @Autowired
    protected FoodDonationRepository foodDonationRepository;

    @Autowired
    protected OrganisationRepository organisationRepository;

    @Autowired
    protected NotificationRepository notificationRepository;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected TransactionTemplate transactionTemplate;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected RaceCoordinatorInspector inspector;

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected ObjectMapper objectMapper;

    protected Organisation verifiedProvider;
    protected Organisation verifiedNgo;

    @BeforeEach
    void setUpBase() {
        assertTargetDatabaseIsPgTest();
        inspector.reset();
        cleanupDatabase();

        verifiedProvider = saveOrganisation(
                "Bakery PG Test",
                OrganisationType.PROVIDER,
                "provider-pg@foodloop.local",
                "PROV-PG-001",
                OrganisationVerificationStatus.VERIFIED
        );
        verifiedNgo = saveOrganisation(
                "Rescue Kitchen PG Test",
                OrganisationType.NGO,
                "ngo-pg@foodloop.local",
                "NGO-PG-001",
                OrganisationVerificationStatus.VERIFIED
        );
    }

    @AfterEach
    void tearDownBase() {
        inspector.reset();
        SecurityContextHolder.clearContext();
        cleanupDatabase();
    }

    protected void assertTargetDatabaseIsPgTest() {
        String currentDb = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        assertEquals("foodloop_test_db", currentDb,
                "Integration tests must run ONLY against foodloop_test_db, never development foodloop_db");
    }

    protected void cleanupDatabase() {
        assertTargetDatabaseIsPgTest();
        notificationRepository.deleteAllInBatch();
        collectionVerificationRepository.deleteAllInBatch();
        pickupVerificationTokenRepository.deleteAllInBatch();
        pickupRepository.deleteAllInBatch();
        donationRequestRepository.deleteAllInBatch();
        foodDonationRepository.deleteAllInBatch();
        jdbcTemplate.update("UPDATE organisations SET reviewed_by_user_id = NULL WHERE reviewed_by_user_id IS NOT NULL");
        userRepository.deleteAllInBatch();
        organisationRepository.deleteAllInBatch();
    }

    protected Organisation saveOrganisation(
            String name,
            OrganisationType type,
            String email,
            String regNum,
            OrganisationVerificationStatus status
    ) {
        return organisationRepository.saveAndFlush(new Organisation(
                name,
                type,
                "PostgreSQL integration test org",
                email,
                "1234567890",
                regNum,
                "100 Test Street",
                status
        ));
    }

    protected FoodDonation saveDonation(
            Organisation provider,
            DonationStatus status,
            LocalDateTime now,
            int hoursUntilDeadline
    ) {
        return foodDonationRepository.saveAndFlush(new FoodDonation(
                "Surplus Meal Crates",
                "Fresh prepared meals",
                FoodCategory.COOKED_MEALS,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                now.minusHours(1),
                now.plusHours(hoursUntilDeadline),
                "Keep refrigerated",
                "None",
                true,
                "100 Test Street",
                status,
                provider
        ));
    }

    protected DonationRequest saveApprovedRequest(FoodDonation donation, Organisation ngo, String quantity) {
        return donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                ngo,
                new BigDecimal(quantity),
                QuantityUnit.KG,
                DonationRequestStatus.APPROVED,
                "Approved for pickup",
                null
        ));
    }

    protected Pickup savePickup(DonationRequest request, PickupStatus status, LocalDateTime scheduledAt) {
        Pickup pickup = new Pickup(
                request,
                scheduledAt,
                "100 Test Street",
                "Loading dock"
        );
        if (status == PickupStatus.CONFIRMED) {
            pickup.transitionStatus(PickupStatus.CONFIRMED);
        } else if (status == PickupStatus.IN_PROGRESS) {
            pickup.transitionStatus(PickupStatus.CONFIRMED);
            pickup.transitionStatus(PickupStatus.IN_PROGRESS);
        } else if (status == PickupStatus.CANCELLED || status == PickupStatus.FAILED) {
            pickup.transitionStatus(status);
        } else if (status != PickupStatus.SCHEDULED) {
            throw new IllegalArgumentException("Unsupported initial test status: " + status);
        }
        return pickupRepository.saveAndFlush(pickup);
    }

    protected User saveUser(Organisation org, String email, UserRole role) {
        return userRepository.saveAndFlush(new User(
                "Test",
                "User",
                email,
                "$2a$10$7EqJtq98hPqEX7fNZaFWoOe7n4W7jP8X5V6m8r2Q5xQ5xQ5xQ5xQ5",
                "1234567890",
                role,
                UserStatus.ACTIVE,
                org
        ));
    }

    protected String createUserAndGenerateJwt(Organisation org, String email, UserRole role) {
        User user = saveUser(org, email, role);
        return jwtService.generateToken(CustomUserDetails.fromUser(user));
    }

    protected void authenticateAs(User user) {
        CustomUserDetails details = CustomUserDetails.fromUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    protected void authenticateAs(Organisation org) {
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(),
                org.getEmail(),
                "encoded-password",
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.ACTIVE,
                org.getId(),
                org.getName(),
                org.getVerificationStatus(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    protected TransactionTemplate requiresNewTx() {
        TransactionTemplate template = new TransactionTemplate(transactionTemplate.getTransactionManager());
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    protected Long currentPostgresXactId() {
        return jdbcTemplate.queryForObject("SELECT pg_current_xact_id()::text::bigint", Long.class);
    }
}
