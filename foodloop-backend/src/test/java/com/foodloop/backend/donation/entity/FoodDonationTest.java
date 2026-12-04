package com.foodloop.backend.donation.entity;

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

class FoodDonationTest {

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

    private Organisation createProviderOrganisation() {
        Organisation org = new Organisation(
                "Grand Hotel Kitchen",
                OrganisationType.PROVIDER,
                "Surplus catering meals",
                "kitchen@grandhotel.com",
                "+918023456789",
                "HOTEL-REG-001",
                "42 Ocean Boulevard",
                OrganisationVerificationStatus.VERIFIED
        );
        org.setId(UUID.randomUUID());
        return org;
    }

    private FoodDonation createValidDonation(Organisation provider) {
        LocalDateTime preparedAt = LocalDateTime.now().minusHours(1);
        LocalDateTime availableUntil = LocalDateTime.now().plusHours(4);

        return new FoodDonation(
                "Fresh Vegetable Biryani Trays",
                "Prepared surplus trays from lunch buffet",
                FoodCategory.COOKED_MEALS,
                new BigDecimal("25.50"),
                QuantityUnit.KG,
                preparedAt,
                availableUntil,
                "Keep refrigerated below 5C",
                "Contains cashews and ghee (dairy)",
                true,
                "42 Ocean Boulevard, Service Gate 2",
                null,
                provider
        );
    }

    @Test
    @DisplayName("New FoodDonation should default to DRAFT status")
    void newDonationShouldDefaultToDraftStatus() {
        FoodDonation defaultEmpty = new FoodDonation();
        assertEquals(DonationStatus.DRAFT, defaultEmpty.getStatus());

        FoodDonation constructedWithNullStatus = createValidDonation(createProviderOrganisation());
        assertEquals(DonationStatus.DRAFT, constructedWithNullStatus.getStatus());
    }

    @Test
    @DisplayName("Valid FoodDonation should pass all Bean Validation constraints")
    void validDonationShouldPassValidation() {
        FoodDonation donation = createValidDonation(createProviderOrganisation());
        Set<ConstraintViolation<FoodDonation>> violations = validator.validate(donation);
        assertTrue(violations.isEmpty(), "Expected no violations, found: " + violations);
    }

    @Test
    @DisplayName("Quantity must be greater than zero and properly scaled")
    void invalidQuantityShouldFailValidation() {
        Organisation provider = createProviderOrganisation();

        FoodDonation zeroQty = createValidDonation(provider);
        zeroQty.setQuantity(BigDecimal.ZERO);
        assertFalse(validator.validate(zeroQty).isEmpty());

        FoodDonation negativeQty = createValidDonation(provider);
        negativeQty.setQuantity(new BigDecimal("-10.00"));
        assertFalse(validator.validate(negativeQty).isEmpty());

        FoodDonation nullQty = createValidDonation(provider);
        nullQty.setQuantity(null);
        assertFalse(validator.validate(nullQty).isEmpty());

        FoodDonation excessiveFraction = createValidDonation(provider);
        excessiveFraction.setQuantity(new BigDecimal("5.123"));
        assertFalse(validator.validate(excessiveFraction).isEmpty());
    }

    @Test
    @DisplayName("Collection deadline must be strictly after preparation time")
    void invalidDeadlineShouldFailValidation() {
        Organisation provider = createProviderOrganisation();
        LocalDateTime baseTime = LocalDateTime.now();

        FoodDonation equalTime = createValidDonation(provider);
        equalTime.setPreparedAt(baseTime);
        equalTime.setAvailableUntil(baseTime);
        Set<ConstraintViolation<FoodDonation>> equalViolations = validator.validate(equalTime);
        assertFalse(equalViolations.isEmpty());
        assertTrue(equalViolations.stream().anyMatch(v ->
                v.getMessage().contains("Collection deadline must be after preparation time")));

        FoodDonation beforeTime = createValidDonation(provider);
        beforeTime.setPreparedAt(baseTime);
        beforeTime.setAvailableUntil(baseTime.minusMinutes(30));
        Set<ConstraintViolation<FoodDonation>> beforeViolations = validator.validate(beforeTime);
        assertFalse(beforeViolations.isEmpty());
        assertTrue(beforeViolations.stream().anyMatch(v ->
                v.getMessage().contains("Collection deadline must be after preparation time")));
    }

    @Test
    @DisplayName("Food safety confirmation must be explicitly recorded (cannot be null)")
    void nullFoodSafetyConfirmedShouldFailValidation() {
        FoodDonation donation = createValidDonation(createProviderOrganisation());
        donation.setFoodSafetyConfirmed(null);

        Set<ConstraintViolation<FoodDonation>> violations = validator.validate(donation);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v ->
                v.getMessage().contains("Food safety confirmation must be explicitly recorded")));
    }

    @Test
    @DisplayName("Required donation fields should fail validation when blank or null")
    void missingRequiredFieldsShouldFailValidation() {
        FoodDonation donation = new FoodDonation();
        Set<ConstraintViolation<FoodDonation>> violations = validator.validate(donation);
        assertFalse(violations.isEmpty());
        assertTrue(violations.size() >= 8);
    }

    @Test
    @DisplayName("Valid status transitions should update status while invalid transitions throw")
    void statusTransitionRulesShouldBeEnforced() {
        FoodDonation donation = createValidDonation(createProviderOrganisation());
        assertEquals(DonationStatus.DRAFT, donation.getStatus());

        // Cannot transition DRAFT -> AVAILABLE without safety confirmation
        donation.setFoodSafetyConfirmed(false);
        assertThrows(IllegalStateException.class, () -> donation.transitionStatus(DonationStatus.AVAILABLE));

        // Publish DRAFT -> AVAILABLE once confirmed
        donation.setFoodSafetyConfirmed(true);
        donation.transitionStatus(DonationStatus.AVAILABLE);
        assertEquals(DonationStatus.AVAILABLE, donation.getStatus());

        // Valid chain: AVAILABLE -> FULLY_RESERVED -> COMPLETED
        donation.transitionStatus(DonationStatus.FULLY_RESERVED);
        assertEquals(DonationStatus.FULLY_RESERVED, donation.getStatus());

        donation.transitionStatus(DonationStatus.COMPLETED);
        assertEquals(DonationStatus.COMPLETED, donation.getStatus());

        // Cannot transition out of COMPLETED
        assertThrows(IllegalStateException.class, () -> donation.transitionStatus(DonationStatus.CANCELLED));
        assertThrows(IllegalStateException.class, () -> donation.transitionStatus(DonationStatus.AVAILABLE));
        assertThrows(IllegalArgumentException.class, () -> donation.transitionStatus(null));
    }

    @Test
    @DisplayName("Should verify equals and hashCode contract based on BaseEntity ID")
    void shouldVerifyEqualsAndHashCode() {
        UUID id = UUID.randomUUID();
        FoodDonation d1 = new FoodDonation();
        d1.setId(id);
        FoodDonation d2 = new FoodDonation();
        d2.setId(id);

        assertEquals(d1, d2);
        assertEquals(d1.hashCode(), d2.hashCode());
    }

    @Test
    @DisplayName("FoodDonation should define a JPA @Version field for optimistic locking")
    void shouldDefineOptimisticLockingVersionField() throws NoSuchFieldException {
        var versionField = FoodDonation.class.getDeclaredField("version");
        assertNotNull(versionField.getAnnotation(Version.class));
        assertEquals(Long.class, versionField.getType());

        FoodDonation donation = new FoodDonation();
        assertNull(donation.getVersion());
    }
}
