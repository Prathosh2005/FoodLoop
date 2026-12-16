package com.foodloop.backend.request.entity;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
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

class DonationRequestTest {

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

    private Organisation createOrg(String name, OrganisationType type) {
        Organisation org = new Organisation(
                name, type, "Desc", name.toLowerCase().replace(" ", "") + "@test.org",
                "1234567890", "REG-" + UUID.randomUUID().toString().substring(0, 8),
                "123 St", OrganisationVerificationStatus.VERIFIED
        );
        org.setId(UUID.randomUUID());
        return org;
    }

    private FoodDonation createDonation(Organisation provider) {
        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = new FoodDonation(
                "Fresh Soup", "Hot soup", FoodCategory.COOKED_MEALS,
                new BigDecimal("20.00"), QuantityUnit.LITRE,
                now.minusHours(1), now.plusHours(5),
                "Keep hot", "None", true, "123 St",
                DonationStatus.AVAILABLE, provider
        );
        donation.setId(UUID.randomUUID());
        return donation;
    }

    @Test
    @DisplayName("DonationRequestStatus should only allow transitions from PENDING to APPROVED, REJECTED, or CANCELLED")
    void statusTransitionRulesShouldBeEnforced() {
        assertTrue(DonationRequestStatus.PENDING.canTransitionTo(DonationRequestStatus.APPROVED));
        assertTrue(DonationRequestStatus.PENDING.canTransitionTo(DonationRequestStatus.REJECTED));
        assertTrue(DonationRequestStatus.PENDING.canTransitionTo(DonationRequestStatus.CANCELLED));
        assertFalse(DonationRequestStatus.PENDING.canTransitionTo(DonationRequestStatus.PENDING));
        assertFalse(DonationRequestStatus.PENDING.canTransitionTo(null));
        assertTrue(DonationRequestStatus.PENDING.isActive());
        assertFalse(DonationRequestStatus.PENDING.isTerminal());

        assertTrue(DonationRequestStatus.APPROVED.isActive());
        assertTrue(DonationRequestStatus.APPROVED.isTerminal());
        assertFalse(DonationRequestStatus.APPROVED.canTransitionTo(DonationRequestStatus.CANCELLED));
        assertFalse(DonationRequestStatus.APPROVED.canTransitionTo(DonationRequestStatus.REJECTED));

        assertFalse(DonationRequestStatus.REJECTED.isActive());
        assertTrue(DonationRequestStatus.REJECTED.isTerminal());
        assertFalse(DonationRequestStatus.REJECTED.canTransitionTo(DonationRequestStatus.APPROVED));

        assertFalse(DonationRequestStatus.CANCELLED.isActive());
        assertTrue(DonationRequestStatus.CANCELLED.isTerminal());
        assertFalse(DonationRequestStatus.CANCELLED.canTransitionTo(DonationRequestStatus.APPROVED));
    }

    @Test
    @DisplayName("DonationRequest entity transitionStatus and Bean Validation constraints should work properly")
    void entityValidationAndTransitions() throws NoSuchFieldException {
        Organisation provider = createOrg("City Kitchen", OrganisationType.PROVIDER);
        Organisation ngo = createOrg("Care NGO", OrganisationType.NGO);
        FoodDonation donation = createDonation(provider);

        DonationRequest req = new DonationRequest(
                donation, ngo, new BigDecimal("10.00"), QuantityUnit.LITRE,
                null, "Can pick up today", null
        );
        assertEquals(DonationRequestStatus.PENDING, req.getStatus());
        Set<ConstraintViolation<DonationRequest>> violations = validator.validate(req);
        assertTrue(violations.isEmpty());

        req.transitionStatus(DonationRequestStatus.APPROVED);
        assertEquals(DonationRequestStatus.APPROVED, req.getStatus());
        assertThrows(IllegalStateException.class, () -> req.transitionStatus(DonationRequestStatus.CANCELLED));
        assertThrows(IllegalArgumentException.class, () -> req.transitionStatus(null));

        req.cancelDueToDonationCancellation();
        assertEquals(DonationRequestStatus.CANCELLED, req.getStatus());
        assertThrows(IllegalStateException.class, req::cancelDueToDonationCancellation);

        // Invalid quantity & oversized message
        DonationRequest invalid = new DonationRequest(
                donation, ngo, BigDecimal.ZERO, QuantityUnit.LITRE,
                DonationRequestStatus.PENDING, "x".repeat(501), "y".repeat(501)
        );
        assertEquals(3, validator.validate(invalid).size());

        // Optimistic locking @Version field check
        var versionField = DonationRequest.class.getDeclaredField("version");
        assertNotNull(versionField.getAnnotation(Version.class));
        assertNull(req.getVersion());
    }
}
