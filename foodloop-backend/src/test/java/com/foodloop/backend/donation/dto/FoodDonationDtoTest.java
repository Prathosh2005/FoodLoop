package com.foodloop.backend.donation.dto;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FoodDonationDtoTest {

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

    private CreateFoodDonationRequest createValidRequest() {
        LocalDateTime now = LocalDateTime.now();
        return new CreateFoodDonationRequest(
                "Artisan Sourdough Loaves",
                "Freshly baked unsold loaves from morning batch",
                FoodCategory.BAKERY,
                new BigDecimal("15.00"),
                QuantityUnit.PACKET,
                now.minusHours(2),
                now.plusHours(6),
                "Store in dry cool place",
                "Contains wheat gluten",
                true,
                "12 Baker Street, Downtown"
        );
    }

    @Test
    @DisplayName("Valid CreateFoodDonationRequest and UpdateFoodDonationRequest pass validation")
    void validRequestsShouldPassValidation() {
        CreateFoodDonationRequest createReq = createValidRequest();
        assertTrue(validator.validate(createReq).isEmpty());

        UpdateFoodDonationRequest updateReq = new UpdateFoodDonationRequest(
                createReq.getTitle(),
                createReq.getDescription(),
                createReq.getFoodCategory(),
                createReq.getQuantity(),
                createReq.getQuantityUnit(),
                createReq.getPreparedAt(),
                createReq.getAvailableUntil(),
                createReq.getStorageInstructions(),
                createReq.getAllergenInformation(),
                createReq.getFoodSafetyConfirmed(),
                createReq.getPickupAddress()
        );
        assertTrue(validator.validate(updateReq).isEmpty());
    }

    @Test
    @DisplayName("CreateFoodDonationRequest rejects non-positive quantity, invalid deadline, and null food safety")
    void invalidRequestFieldsShouldFailValidation() {
        CreateFoodDonationRequest badQuantity = createValidRequest();
        badQuantity.setQuantity(BigDecimal.ZERO);
        assertFalse(validator.validate(badQuantity).isEmpty());

        CreateFoodDonationRequest badDeadline = createValidRequest();
        badDeadline.setAvailableUntil(badDeadline.getPreparedAt().minusMinutes(5));
        Set<ConstraintViolation<CreateFoodDonationRequest>> deadlineViolations = validator.validate(badDeadline);
        assertFalse(deadlineViolations.isEmpty());
        assertTrue(deadlineViolations.stream().anyMatch(v ->
                v.getMessage().contains("Collection deadline must be after preparation time")));

        CreateFoodDonationRequest missingSafety = createValidRequest();
        missingSafety.setFoodSafetyConfirmed(null);
        assertFalse(validator.validate(missingSafety).isEmpty());
    }

    @Test
    @DisplayName("UpdateDonationStatusRequest requires a non-null status")
    void updateDonationStatusRequestRequiresStatus() {
        UpdateDonationStatusRequest valid = new UpdateDonationStatusRequest(DonationStatus.AVAILABLE);
        assertTrue(validator.validate(valid).isEmpty());

        UpdateDonationStatusRequest invalid = new UpdateDonationStatusRequest(null);
        assertFalse(validator.validate(invalid).isEmpty());
    }

    @Test
    @DisplayName("FoodDonationResponse maps safe entity details without exposing JPA entity or sensitive fields")
    void foodDonationResponseMapsSafely() {
        UUID orgId = UUID.randomUUID();
        UUID donationId = UUID.randomUUID();
        LocalDateTime preparedAt = LocalDateTime.now().minusHours(1);
        LocalDateTime availableUntil = LocalDateTime.now().plusHours(5);

        Organisation provider = new Organisation(
                "Green Bistro",
                OrganisationType.PROVIDER,
                "Organic kitchen",
                "private-contact@greenbistro.com",
                "+919900112233",
                "SECRET-REG-888",
                "99 Green Lane",
                OrganisationVerificationStatus.VERIFIED
        );
        provider.setId(orgId);

        FoodDonation donation = new FoodDonation(
                "Packaged Fruit Bowls",
                "Sealed fruit bowls",
                FoodCategory.FRUITS,
                new BigDecimal("20.00"),
                QuantityUnit.BOX,
                preparedAt,
                availableUntil,
                "Keep chilled",
                "None",
                true,
                "99 Green Lane, Loading Bay",
                DonationStatus.AVAILABLE,
                provider
        );
        donation.setId(donationId);

        FoodDonationResponse response = FoodDonationResponse.fromEntity(donation);

        assertNotNull(response);
        assertEquals(donationId, response.getId());
        assertEquals("Packaged Fruit Bowls", response.getTitle());
        assertEquals(FoodCategory.FRUITS, response.getFoodCategory());
        assertEquals(new BigDecimal("20.00"), response.getQuantity());
        assertEquals(new BigDecimal("20.00"), response.getRemainingQuantity());
        assertEquals(QuantityUnit.BOX, response.getQuantityUnit());
        assertEquals(DonationStatus.AVAILABLE, response.getStatus());
        assertEquals(orgId, response.getProviderOrganisationId());
        assertEquals("Green Bistro", response.getProviderOrganisationName());

        FoodDonationResponse partial = FoodDonationResponse.fromEntity(donation, new BigDecimal("7.50"));
        assertEquals(new BigDecimal("20.00"), partial.getQuantity());
        assertEquals(new BigDecimal("12.50"), partial.getRemainingQuantity());
        assertEquals(QuantityUnit.BOX, partial.getQuantityUnit());

        FoodDonationResponse clamped = FoodDonationResponse.fromEntity(donation, new BigDecimal("25.00"));
        assertEquals(0, BigDecimal.ZERO.compareTo(clamped.getRemainingQuantity()));

        assertEquals(new BigDecimal("20.00"), FoodDonationResponse.calculateRemainingQuantity(new BigDecimal("20.00"), null));

        // Verify null input safety
        assertNull(FoodDonationResponse.fromEntity(null));

        // Verify no sensitive fields or JPA entity references exist on FoodDonationResponse
        for (Field field : FoodDonationResponse.class.getDeclaredFields()) {
            String name = field.getName().toLowerCase();
            assertFalse(name.contains("password"), "Response DTO must not contain password fields");
            assertFalse(name.contains("email"), "Response DTO must not expose personal/org emails");
            assertFalse(name.contains("phone"), "Response DTO must not expose phone numbers");
            assertFalse(name.contains("registrationnumber"), "Response DTO must not expose registration numbers");
            assertNotEquals(Organisation.class, field.getType(), "Response DTO must not expose Organisation JPA entity directly");
        }
    }
}
