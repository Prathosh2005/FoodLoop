package com.foodloop.backend.request.service;

import com.foodloop.backend.auth.security.CustomUserDetails;
import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.donation.repository.FoodDonationRepository;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.organization.repository.OrganisationRepository;
import com.foodloop.backend.request.dto.DonationRequestResponse;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.exception.InvalidDonationRequestException;
import com.foodloop.backend.request.repository.DonationRequestRepository;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real PostgreSQL concurrency integration test verifying that concurrent approval
 * transactions serialize on {@code SELECT ... FOR UPDATE} against {@code foodloop_test_db}
 * and cannot over-reserve available donation quantity.
 */
@SpringBootTest
@ActiveProfiles("pgtest")
@EnabledIfSystemProperty(named = "foodloop.postgres.integration", matches = "true")
class DonationRequestPostgresConcurrencyTest {

    @DynamicPropertySource
    static void configureTestDatabasePassword(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", DonationRequestPostgresConcurrencyTest::resolveDbPassword);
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
    static class SqlInspectorTestConfig {

        @Bean
        public SqlCaptureInspector sqlCaptureInspector() {
            return new SqlCaptureInspector();
        }

        @Bean
        public HibernatePropertiesCustomizer statementInspectorCustomizer(SqlCaptureInspector inspector) {
            return hibernateProperties ->
                    hibernateProperties.put("hibernate.session_factory.statement_inspector", inspector);
        }
    }

    static class SqlCaptureInspector implements StatementInspector {
        private final List<String> statements = new CopyOnWriteArrayList<>();

        @Override
        public String inspect(String sql) {
            if (sql != null) {
                statements.add(sql);
            }
            return sql;
        }

        void clear() {
            statements.clear();
        }

        List<String> getStatements() {
            return List.copyOf(statements);
        }
    }

    @Autowired
    private DonationRequestService donationRequestService;

    @Autowired
    private DonationRequestRepository donationRequestRepository;

    @Autowired
    private FoodDonationRepository foodDonationRepository;

    @Autowired
    private OrganisationRepository organisationRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SqlCaptureInspector sqlCaptureInspector;

    private Organisation verifiedProvider;
    private Organisation verifiedNgo;

    @BeforeEach
    void setUp() {
        cleanupDatabase();
        sqlCaptureInspector.clear();

        verifiedProvider = organisationRepository.saveAndFlush(new Organisation(
                "Grand Kitchen PG Test",
                OrganisationType.PROVIDER,
                "Test provider",
                "provider-pgtest@foodloop.local",
                "1234567890",
                "PROV-PGTEST-001",
                "100 Baker Street",
                OrganisationVerificationStatus.VERIFIED
        ));

        verifiedNgo = organisationRepository.saveAndFlush(new Organisation(
                "Helping Hands PG Test",
                OrganisationType.NGO,
                "Test NGO",
                "ngo-pgtest@foodloop.local",
                "0987654321",
                "NGO-PGTEST-001",
                "200 Rescue Ave",
                OrganisationVerificationStatus.VERIFIED
        ));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        cleanupDatabase();
    }

    private void cleanupDatabase() {
        donationRequestRepository.deleteAllInBatch();
        foodDonationRepository.deleteAllInBatch();
        organisationRepository.deleteAllInBatch();
    }

    private void authenticateAsProvider(Organisation provider) {
        CustomUserDetails details = new CustomUserDetails(
                UUID.randomUUID(),
                "provider-admin@foodloop.local",
                "encoded-password",
                UserRole.ORGANIZATION_ADMIN,
                UserStatus.ACTIVE,
                provider.getId(),
                provider.getName(),
                OrganisationVerificationStatus.VERIFIED,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ORGANIZATION_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );
    }

    @Test
    @DisplayName("Concurrent approvals on PostgreSQL must serialize via FOR UPDATE, approve only one 15-unit request of 20, and keep donation AVAILABLE")
    void concurrentApprovalsUsePostgreSqlPessimisticLockAndPreventOverReservation() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Bulk Cooked Meals",
                "Surplus meal trays",
                FoodCategory.COOKED_MEALS,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                now.minusHours(1),
                now.plusHours(6),
                "Keep hot",
                "None",
                true,
                "100 Baker Street",
                DonationStatus.AVAILABLE,
                verifiedProvider
        ));

        DonationRequest request1 = donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                verifiedNgo,
                new BigDecimal("15.00"),
                QuantityUnit.KG,
                DonationRequestStatus.PENDING,
                "First request for 15 kg",
                null
        ));

        DonationRequest request2 = donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                verifiedNgo,
                new BigDecimal("15.00"),
                QuantityUnit.KG,
                DonationRequestStatus.PENDING,
                "Second request for 15 kg",
                null
        ));

        sqlCaptureInspector.clear();

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        List<Callable<String>> tasks = List.of(request1.getId(), request2.getId()).stream()
                .<Callable<String>>map(reqId -> () -> {
                    authenticateAsProvider(verifiedProvider);
                    readyLatch.countDown();
                    assertTrue(startLatch.await(10, TimeUnit.SECONDS));
                    try {
                        DonationRequestResponse response = donationRequestService.approveRequest(reqId);
                        assertEquals(DonationRequestStatus.APPROVED, response.getStatus());
                        return "APPROVED:" + reqId;
                    } catch (InsufficientDonationQuantityException ex) {
                        return "CONFLICT:" + reqId;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                })
                .toList();

        List<Future<String>> futures = new ArrayList<>();
        for (Callable<String> task : tasks) {
            futures.add(executor.submit(task));
        }

        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        List<String> outcomes = new ArrayList<>();
        for (Future<String> future : futures) {
            outcomes.add(future.get(15, TimeUnit.SECONDS));
        }
        executor.shutdownNow();

        // 1. Exactly one approval succeeds and one fails with InsufficientDonationQuantityException
        long approvedOutcomes = outcomes.stream().filter(s -> s.startsWith("APPROVED:")).count();
        long conflictOutcomes = outcomes.stream().filter(s -> s.startsWith("CONFLICT:")).count();
        assertEquals(1, approvedOutcomes, "Expected exactly one approval to succeed, outcomes: " + outcomes);
        assertEquals(1, conflictOutcomes, "Expected exactly one approval to fail with conflict, outcomes: " + outcomes);

        // 2. Verify persisted state in PostgreSQL
        BigDecimal totalApproved = donationRequestRepository.sumApprovedQuantityByDonationId(donation.getId());
        assertNotNull(totalApproved);
        assertEquals(0, new BigDecimal("15.00").compareTo(totalApproved),
                "Approved quantity sum must be exactly 15.00, got: " + totalApproved);
        assertTrue(totalApproved.compareTo(donation.getQuantity()) <= 0,
                "Approved quantity sum must never exceed total donation quantity");

        DonationRequest reloadedReq1 = donationRequestRepository.findById(request1.getId()).orElseThrow();
        DonationRequest reloadedReq2 = donationRequestRepository.findById(request2.getId()).orElseThrow();
        List<DonationRequestStatus> finalStatuses = List.of(reloadedReq1.getStatus(), reloadedReq2.getStatus());
        assertEquals(1, finalStatuses.stream().filter(s -> s == DonationRequestStatus.APPROVED).count());
        assertEquals(1, finalStatuses.stream().filter(s -> s == DonationRequestStatus.PENDING).count());

        FoodDonation reloadedDonation = foodDonationRepository.findById(donation.getId()).orElseThrow();
        assertEquals(DonationStatus.AVAILABLE, reloadedDonation.getStatus(),
                "Donation must remain AVAILABLE because 5.00 kg remains unreserved");

        // 3. Verify PostgreSQL pessimistic row locking SQL (SELECT ... FOR UPDATE / FOR NO KEY UPDATE) was executed
        //    on both food_donations and donation_requests, without a JOIN FETCH hydration query prior to locking.
        List<String> capturedSql = sqlCaptureInspector.getStatements();
        assertFalse(capturedSql.isEmpty(), "Expected StatementInspector to capture executed SQL statements");
        long donationLockQueries = capturedSql.stream()
                .map(sql -> sql.toLowerCase(Locale.ROOT))
                .filter(sql -> sql.contains("food_donations") && (sql.contains("for update") || sql.contains("for no key update")))
                .count();
        long requestLockQueries = capturedSql.stream()
                .map(sql -> sql.toLowerCase(Locale.ROOT))
                .filter(sql -> sql.contains("donation_requests") && (sql.contains("for update") || sql.contains("for no key update")))
                .count();
        assertTrue(donationLockQueries >= 2,
                "Expected at least 2 PostgreSQL pessimistic lock queries on food_donations, found: "
                        + donationLockQueries + " in SQL: " + capturedSql);
        assertTrue(requestLockQueries >= 2,
                "Expected at least 2 PostgreSQL pessimistic lock queries on donation_requests, found: "
                        + requestLockQueries + " in SQL: " + capturedSql);

        // Verify scalar preflight (food_donation_id only) ran without joining food_donations prior to locking
        boolean hasJoinFetchBeforeLock = capturedSql.stream()
                .map(sql -> sql.toLowerCase(Locale.ROOT))
                .anyMatch(sql -> sql.contains("from donation_requests") && sql.contains("join food_donations")
                        && !sql.contains("for update") && !sql.contains("for no key update"));
        assertFalse(hasJoinFetchBeforeLock,
                "approveRequest must use scalar preflight without joining food_donations before locking: " + capturedSql);
    }

    @Test
    @DisplayName("Concurrent approvals of the exact same request serialize cleanly via FoodDonation -> DonationRequest locks")
    void concurrentApprovalsOfSameRequestAllowOnlySingleApproval() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Fresh Bakery Loaves",
                "Artisan bread",
                FoodCategory.BAKERY,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                now.minusHours(1),
                now.plusHours(6),
                "Dry cool place",
                "Gluten",
                true,
                "100 Baker Street",
                DonationStatus.AVAILABLE,
                verifiedProvider
        ));

        DonationRequest sharedRequest = donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                verifiedNgo,
                new BigDecimal("10.00"),
                QuantityUnit.KG,
                DonationRequestStatus.PENDING,
                "Request 10 kg",
                null
        ));

        sqlCaptureInspector.clear();

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<String> task = () -> {
            authenticateAsProvider(verifiedProvider);
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            try {
                DonationRequestResponse response = donationRequestService.approveRequest(sharedRequest.getId());
                assertEquals(DonationRequestStatus.APPROVED, response.getStatus());
                return "APPROVED";
            } catch (InvalidDonationRequestException ex) {
                return "ALREADY_PROCESSED";
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<String> future1 = executor.submit(task);
        Future<String> future2 = executor.submit(task);
        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        List<String> outcomes = List.of(future1.get(15, TimeUnit.SECONDS), future2.get(15, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(1, outcomes.stream().filter("APPROVED"::equals).count(), "Expected exactly 1 approval: " + outcomes);
        assertEquals(1, outcomes.stream().filter("ALREADY_PROCESSED"::equals).count(),
                "Expected competing approval on same request to fail with InvalidDonationRequestException: " + outcomes);

        BigDecimal totalApproved = donationRequestRepository.sumApprovedQuantityByDonationId(donation.getId());
        assertEquals(0, new BigDecimal("10.00").compareTo(totalApproved));
        assertEquals(DonationStatus.AVAILABLE, foodDonationRepository.findById(donation.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.APPROVED, donationRequestRepository.findById(sharedRequest.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Competing approval sees committed FULLY_RESERVED state after blocking on FoodDonation lock (no L1 stale read)")
    void competingApprovalObservesCommittedFullyReservedDonationWithoutStaleRead() throws Exception {
        Organisation secondVerifiedNgo = organisationRepository.saveAndFlush(new Organisation(
                "Community Care PG Test",
                OrganisationType.NGO,
                "Second Test NGO",
                "ngo2-pgtest@foodloop.local",
                "0987654322",
                "NGO-PGTEST-002",
                "300 Rescue Blvd",
                OrganisationVerificationStatus.VERIFIED
        ));

        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Cooked Vegetable Curry",
                "Hot containers",
                FoodCategory.COOKED_MEALS,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                now.minusHours(1),
                now.plusHours(6),
                "Keep refrigerated",
                "None",
                true,
                "100 Baker Street",
                DonationStatus.AVAILABLE,
                verifiedProvider
        ));

        DonationRequest fullRequest = donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                verifiedNgo,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                DonationRequestStatus.PENDING,
                "Full 20 kg request",
                null
        ));

        DonationRequest competingRequest = donationRequestRepository.saveAndFlush(new DonationRequest(
                donation,
                secondVerifiedNgo,
                new BigDecimal("5.00"),
                QuantityUnit.KG,
                DonationRequestStatus.PENDING,
                "Competing 5 kg request",
                null
        ));

        TransactionTemplate isolatedTxTemplate = new TransactionTemplate(transactionTemplate.getTransactionManager());
        isolatedTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        CountDownLatch txALockedDonationLatch = new CountDownLatch(1);
        CountDownLatch txBStartedLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> txAFuture = executor.submit(() -> isolatedTxTemplate.execute(status -> {
            FoodDonation lockedDonation = foodDonationRepository.findByIdForUpdate(donation.getId()).orElseThrow();
            DonationRequest lockedFull = donationRequestRepository.findByIdForUpdate(fullRequest.getId()).orElseThrow();

            txALockedDonationLatch.countDown();
            try {
                assertTrue(txBStartedLatch.await(10, TimeUnit.SECONDS));
                // Wait deterministically until Tx B is actively blocked in PostgreSQL waiting on the row lock
                long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                boolean txBWaiting = false;
                while (System.nanoTime() < deadlineNanos) {
                    Integer waiters = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM pg_stat_activity WHERE datname = current_database() " +
                                    "AND wait_event_type = 'Lock' AND pid <> pg_backend_pid()",
                            Integer.class
                    );
                    if (waiters != null && waiters > 0) {
                        txBWaiting = true;
                        break;
                    }
                    Thread.sleep(10);
                }
                assertTrue(txBWaiting, "Expected Tx B to block on PostgreSQL FoodDonation lock after scalar preflight");
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while synchronizing concurrency test", ex);
            }

            lockedFull.transitionStatus(DonationRequestStatus.APPROVED);
            donationRequestRepository.saveAndFlush(lockedFull);
            lockedDonation.transitionStatus(DonationStatus.FULLY_RESERVED);
            foodDonationRepository.saveAndFlush(lockedDonation);
            return "COMMITTED_FULL";
        }));

        Future<String> txBFuture = executor.submit(() -> {
            assertTrue(txALockedDonationLatch.await(10, TimeUnit.SECONDS));
            authenticateAsProvider(verifiedProvider);
            txBStartedLatch.countDown();
            try {
                donationRequestService.approveRequest(competingRequest.getId());
                return "UNEXPECTED_SUCCESS";
            } catch (InsufficientDonationQuantityException ex) {
                return "CONFLICT:" + ex.getMessage();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        String txAOutcome = txAFuture.get(15, TimeUnit.SECONDS);
        String txBOutcome = txBFuture.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertEquals("COMMITTED_FULL", txAOutcome);
        assertTrue(txBOutcome.startsWith("CONFLICT:"),
                "Expected Tx B to see freshly committed FULLY_RESERVED state without L1 stale read, got: " + txBOutcome);

        BigDecimal totalApproved = donationRequestRepository.sumApprovedQuantityByDonationId(donation.getId());
        assertEquals(0, new BigDecimal("20.00").compareTo(totalApproved));
        assertEquals(DonationStatus.FULLY_RESERVED, foodDonationRepository.findById(donation.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.APPROVED, donationRequestRepository.findById(fullRequest.getId()).orElseThrow().getStatus());
        assertEquals(DonationRequestStatus.PENDING, donationRequestRepository.findById(competingRequest.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Verify two concurrent PostgreSQL transactions execute independently with distinct transaction IDs")
    void concurrentTransactionsAreIndependentInPostgreSql() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = foodDonationRepository.saveAndFlush(new FoodDonation(
                "Fresh Produce Boxes",
                "Assorted vegetables",
                FoodCategory.VEGETABLES,
                new BigDecimal("20.00"),
                QuantityUnit.KG,
                now.minusHours(1),
                now.plusHours(5),
                "Cool storage",
                "None",
                true,
                "100 Baker Street",
                DonationStatus.AVAILABLE,
                verifiedProvider
        ));

        TransactionTemplate isolatedTxTemplate = new TransactionTemplate(transactionTemplate.getTransactionManager());
        isolatedTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<Long> txTask = () -> {
            readyLatch.countDown();
            assertTrue(startLatch.await(10, TimeUnit.SECONDS));
            return isolatedTxTemplate.execute(status -> {
                foodDonationRepository.findByIdForUpdate(donation.getId()).orElseThrow();
                return jdbcTemplate.queryForObject("SELECT pg_current_xact_id()::text::bigint", Long.class);
            });
        };

        Future<Long> tx1Future = executor.submit(txTask);
        Future<Long> tx2Future = executor.submit(txTask);
        assertTrue(readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();

        Long tx1Id = tx1Future.get(15, TimeUnit.SECONDS);
        Long tx2Id = tx2Future.get(15, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertNotNull(tx1Id);
        assertNotNull(tx2Id);
        Set<Long> distinctTxIds = new HashSet<>(List.of(tx1Id, tx2Id));
        assertEquals(2, distinctTxIds.size(), "Concurrent threads must run in distinct PostgreSQL transactions");
    }
}
