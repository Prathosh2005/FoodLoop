package com.foodloop.backend.pickup.entity;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Version;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PickupTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    private DonationRequest createApprovedRequest() {
        Organisation provider = new Organisation(
                "City Bakery", OrganisationType.PROVIDER, "Desc", "bakery@city.com",
                "1234567890", "PROV-1", "12 Bakery St", OrganisationVerificationStatus.VERIFIED
        );
        provider.setId(UUID.randomUUID());

        Organisation ngo = new Organisation(
                "Helping Hands", OrganisationType.NGO, "Desc", "ngo@hands.org",
                "0987654321", "NGO-1", "34 Care Ave", OrganisationVerificationStatus.VERIFIED
        );
        ngo.setId(UUID.randomUUID());

        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = new FoodDonation(
                "Fresh Bread", "Loaves", FoodCategory.BAKERY,
                new BigDecimal("20.00"), QuantityUnit.KG,
                now.minusHours(1), now.plusHours(5),
                "Dry", "Gluten", true, "12 Bakery St",
                DonationStatus.AVAILABLE, provider
        );
        donation.setId(UUID.randomUUID());

        DonationRequest request = new DonationRequest(
                donation, ngo, new BigDecimal("10.00"), QuantityUnit.KG,
                DonationRequestStatus.APPROVED, "Ready to collect", null
        );
        request.setId(UUID.randomUUID());
        return request;
    }

    @Test
    @DisplayName("PickupStatus should enforce lifecycle transition rules including IN_PROGRESS -> COMPLETED")
    void statusTransitionsShouldBeEnforced() {
        // SCHEDULED -> CONFIRMED, CANCELLED, FAILED
        assertTrue(PickupStatus.SCHEDULED.canTransitionTo(PickupStatus.CONFIRMED));
        assertTrue(PickupStatus.SCHEDULED.canTransitionTo(PickupStatus.CANCELLED));
        assertTrue(PickupStatus.SCHEDULED.canTransitionTo(PickupStatus.FAILED));
        assertFalse(PickupStatus.SCHEDULED.canTransitionTo(PickupStatus.SCHEDULED));
        assertFalse(PickupStatus.SCHEDULED.canTransitionTo(PickupStatus.IN_PROGRESS));
        assertFalse(PickupStatus.SCHEDULED.canTransitionTo(PickupStatus.COMPLETED));
        assertFalse(PickupStatus.SCHEDULED.canTransitionTo(null));
        assertFalse(PickupStatus.SCHEDULED.isTerminal());

        // CONFIRMED -> IN_PROGRESS, SCHEDULED (reschedule), CANCELLED, FAILED
        assertTrue(PickupStatus.CONFIRMED.canTransitionTo(PickupStatus.IN_PROGRESS));
        assertTrue(PickupStatus.CONFIRMED.canTransitionTo(PickupStatus.SCHEDULED));
        assertTrue(PickupStatus.CONFIRMED.canTransitionTo(PickupStatus.CANCELLED));
        assertTrue(PickupStatus.CONFIRMED.canTransitionTo(PickupStatus.FAILED));
        assertFalse(PickupStatus.CONFIRMED.canTransitionTo(PickupStatus.CONFIRMED));
        assertFalse(PickupStatus.CONFIRMED.canTransitionTo(PickupStatus.COMPLETED));
        assertFalse(PickupStatus.CONFIRMED.isTerminal());

        // IN_PROGRESS -> FAILED, COMPLETED
        assertTrue(PickupStatus.IN_PROGRESS.canTransitionTo(PickupStatus.FAILED));
        assertTrue(PickupStatus.IN_PROGRESS.canTransitionTo(PickupStatus.COMPLETED));
        assertFalse(PickupStatus.IN_PROGRESS.canTransitionTo(PickupStatus.CANCELLED));
        assertFalse(PickupStatus.IN_PROGRESS.canTransitionTo(PickupStatus.SCHEDULED));
        assertFalse(PickupStatus.IN_PROGRESS.canTransitionTo(PickupStatus.CONFIRMED));
        assertFalse(PickupStatus.IN_PROGRESS.isTerminal());

        // Terminal states: COMPLETED, CANCELLED, FAILED
        for (PickupStatus terminal : Set.of(PickupStatus.COMPLETED, PickupStatus.CANCELLED, PickupStatus.FAILED)) {
            assertTrue(terminal.isTerminal());
            assertTrue(terminal.getAllowedTransitions().isEmpty());
            for (PickupStatus target : PickupStatus.values()) {
                assertFalse(terminal.canTransitionTo(target));
            }
        }
    }

    @Test
    @DisplayName("PickupStatus blocking-status set should be immutable and allow replacement only for CANCELLED and FAILED")
    void blockingStatusesAndReplacementRules() {
        Set<PickupStatus> blocking = PickupStatus.getBlockingStatuses();
        assertEquals(
                Set.of(PickupStatus.SCHEDULED, PickupStatus.CONFIRMED, PickupStatus.IN_PROGRESS, PickupStatus.COMPLETED),
                blocking
        );
        assertThrows(UnsupportedOperationException.class, () -> blocking.add(PickupStatus.CANCELLED));
        assertThrows(UnsupportedOperationException.class, () -> blocking.remove(PickupStatus.SCHEDULED));

        assertTrue(PickupStatus.SCHEDULED.isBlocking());
        assertTrue(PickupStatus.CONFIRMED.isBlocking());
        assertTrue(PickupStatus.IN_PROGRESS.isBlocking());
        assertTrue(PickupStatus.COMPLETED.isBlocking());

        assertFalse(PickupStatus.CANCELLED.isBlocking());
        assertFalse(PickupStatus.FAILED.isBlocking());
        assertTrue(PickupStatus.CANCELLED.permitsReplacement());
        assertTrue(PickupStatus.FAILED.permitsReplacement());
        assertFalse(PickupStatus.COMPLETED.permitsReplacement());
        assertFalse(PickupStatus.SCHEDULED.permitsReplacement());
    }

    @Test
    @DisplayName("Pickup entity should default to SCHEDULED, pass Bean Validation, and define @Version & STRING enum")
    void pickupEntityDefaultsValidationAndAnnotations() throws NoSuchFieldException {
        Pickup defaultPickup = new Pickup();
        assertEquals(PickupStatus.SCHEDULED, defaultPickup.getStatus());
        assertNull(defaultPickup.getActualCollectedAt());
        assertNull(defaultPickup.getVersion());

        DonationRequest approvedRequest = createApprovedRequest();
        Pickup validPickup = new Pickup(
                approvedRequest,
                LocalDateTime.now().plusHours(2),
                "12 Bakery St, Loading Bay",
                "Call on arrival",
                null,
                null
        );
        assertEquals(PickupStatus.SCHEDULED, validPickup.getStatus());
        assertNull(validPickup.getActualCollectedAt());
        assertTrue(validator.validate(validPickup).isEmpty());

        Pickup fourArgPickup = new Pickup(
                approvedRequest,
                LocalDateTime.now().plusHours(2),
                "12 Bakery St, Loading Bay",
                "Call on arrival"
        );
        assertEquals(PickupStatus.SCHEDULED, fourArgPickup.getStatus());

        // Direct construction in non-SCHEDULED status (especially COMPLETED) must be rejected
        for (PickupStatus disallowed : Set.of(
                PickupStatus.CONFIRMED, PickupStatus.IN_PROGRESS,
                PickupStatus.COMPLETED, PickupStatus.CANCELLED, PickupStatus.FAILED
        )) {
            assertThrows(IllegalArgumentException.class, () -> new Pickup(
                    approvedRequest,
                    LocalDateTime.now().plusHours(2),
                    "12 Bakery St, Loading Bay",
                    null,
                    disallowed,
                    null
            ));
        }

        // Transition lifecycle on entity
        validPickup.transitionStatus(PickupStatus.CONFIRMED);
        assertEquals(PickupStatus.CONFIRMED, validPickup.getStatus());
        validPickup.transitionStatus(PickupStatus.SCHEDULED);
        assertEquals(PickupStatus.SCHEDULED, validPickup.getStatus());
        validPickup.transitionStatus(PickupStatus.CONFIRMED);
        validPickup.transitionStatus(PickupStatus.IN_PROGRESS);
        assertThrows(IllegalStateException.class, () -> validPickup.transitionStatus(PickupStatus.COMPLETED));
        assertThrows(IllegalArgumentException.class, () -> validPickup.transitionStatus(null));

        // Direct setStatus setter does not exist (prevents bypassing lifecycle rules)
        assertThrows(NoSuchMethodException.class, () -> Pickup.class.getMethod("setStatus", PickupStatus.class));

        // Only markCompleted(LocalDateTime) completes IN_PROGRESS -> COMPLETED and records actualCollectedAt once
        LocalDateTime collectedAt = LocalDateTime.now();
        assertThrows(IllegalArgumentException.class, () -> validPickup.markCompleted(null));
        validPickup.markCompleted(collectedAt);
        assertEquals(PickupStatus.COMPLETED, validPickup.getStatus());
        assertEquals(collectedAt, validPickup.getActualCollectedAt());
        assertThrows(IllegalStateException.class, () -> validPickup.markCompleted(collectedAt.plusMinutes(1)));

        // Required & length constraints
        Pickup invalid = new Pickup(
                null,
                null,
                "  ",
                "x".repeat(501),
                PickupStatus.SCHEDULED,
                "r".repeat(501)
        );
        Set<ConstraintViolation<Pickup>> violations = validator.validate(invalid);
        assertEquals(5, violations.size());

        // Enum persistence and @Version annotations
        var statusField = Pickup.class.getDeclaredField("status");
        Enumerated enumerated = statusField.getAnnotation(Enumerated.class);
        assertNotNull(enumerated);
        assertEquals(EnumType.STRING, enumerated.value());

        var versionField = Pickup.class.getDeclaredField("version");
        assertNotNull(versionField.getAnnotation(Version.class));
        assertEquals(Long.class, versionField.getType());
    }
}
