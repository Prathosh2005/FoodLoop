package com.foodloop.backend.pickup.dto;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.pickup.entity.Pickup;
import com.foodloop.backend.pickup.entity.PickupStatus;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PickupDtoTest {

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

    @Test
    @DisplayName("Request DTOs validate scheduledPickupAt, collectionAddress, instructions, and reason constraints")
    void requestDtoValidationRules() {
        LocalDateTime future = LocalDateTime.now().plusHours(2);

        SchedulePickupRequest validSchedule = new SchedulePickupRequest(future, "12 Bakery Lane", "Dock 2");
        assertTrue(validator.validate(validSchedule).isEmpty());

        SchedulePickupRequest invalidSchedule = new SchedulePickupRequest(null, "  ", "x".repeat(501));
        assertEquals(3, validator.validate(invalidSchedule).size());

        ReschedulePickupRequest validReschedule = new ReschedulePickupRequest(future.plusHours(1), "Traffic delay");
        assertTrue(validator.validate(validReschedule).isEmpty());

        ReschedulePickupRequest invalidReschedule = new ReschedulePickupRequest(null, "r".repeat(501));
        assertEquals(2, validator.validate(invalidReschedule).size());

        PickupStatusReasonRequest validReason = new PickupStatusReasonRequest("Driver unavailable");
        assertTrue(validator.validate(validReason).isEmpty());

        PickupStatusReasonRequest blankReason = new PickupStatusReasonRequest("   ");
        assertFalse(validator.validate(blankReason).isEmpty());

        PickupStatusReasonRequest longReason = new PickupStatusReasonRequest("r".repeat(501));
        assertFalse(validator.validate(longReason).isEmpty());
    }

    @Test
    @DisplayName("PickupResponse and PickupSummaryResponse map safely without exposing JPA entities, credentials, @Version, or actualCollectedAt")
    void responseDtosMapSafely() {
        Organisation provider = new Organisation(
                "Grand Kitchen", OrganisationType.PROVIDER, "Desc", "secret-prov@kitchen.com",
                "+919988776655", "PROV-REG-1", "10 Main St", OrganisationVerificationStatus.VERIFIED
        );
        provider.setId(UUID.randomUUID());

        Organisation ngo = new Organisation(
                "Helping Hands", OrganisationType.NGO, "Desc", "secret-ngo@ngo.org",
                "+919911223344", "NGO-REG-1", "20 NGO Rd", OrganisationVerificationStatus.VERIFIED
        );
        ngo.setId(UUID.randomUUID());

        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = new FoodDonation(
                "Vegetable Biryani", "Hot trays", FoodCategory.COOKED_MEALS,
                new BigDecimal("25.00"), QuantityUnit.KG,
                now.minusHours(1), now.plusHours(5),
                "Keep hot", "None", true, "10 Main St",
                DonationStatus.FULLY_RESERVED, provider
        );
        donation.setId(UUID.randomUUID());

        DonationRequest request = new DonationRequest(
                donation, ngo, new BigDecimal("25.00"), QuantityUnit.KG,
                DonationRequestStatus.APPROVED, "Collecting at 4 PM", null
        );
        request.setId(UUID.randomUUID());

        Pickup pickup = new Pickup(
                request, now.plusHours(2), "10 Main St, Gate B", "Ring bell"
        );
        pickup.transitionStatus(PickupStatus.CONFIRMED);
        pickup.setId(UUID.randomUUID());

        PickupResponse response = PickupResponse.fromEntity(pickup);
        assertNotNull(response);
        assertEquals(pickup.getId(), response.getId());
        assertEquals(request.getId(), response.getDonationRequestId());
        assertEquals(donation.getId(), response.getFoodDonationId());
        assertEquals("Vegetable Biryani", response.getDonationTitle());
        assertEquals(new BigDecimal("25.00"), response.getRequestedQuantity());
        assertEquals(QuantityUnit.KG, response.getQuantityUnit());
        assertEquals("Grand Kitchen", response.getProviderOrganisationName());
        assertEquals("Helping Hands", response.getNgoOrganisationName());
        assertEquals(PickupStatus.CONFIRMED, response.getStatus());

        PickupSummaryResponse summary = PickupSummaryResponse.fromEntity(pickup);
        assertNotNull(summary);
        assertEquals(pickup.getId(), summary.getId());
        assertEquals("Grand Kitchen", summary.getProviderOrganisationName());
        assertEquals("Helping Hands", summary.getNgoOrganisationName());

        assertNull(PickupResponse.fromEntity(null));
        assertNull(PickupSummaryResponse.fromEntity(null));

        for (Field field : PickupResponse.class.getDeclaredFields()) {
            String name = field.getName().toLowerCase();
            assertFalse(name.contains("password"));
            assertFalse(name.contains("email"));
            assertFalse(name.contains("phone"));
            assertFalse(name.contains("registration"));
            assertFalse(name.contains("version"));
            assertFalse(name.contains("actualcollectedat"));
            assertNotEquals(Pickup.class, field.getType());
            assertNotEquals(DonationRequest.class, field.getType());
            assertNotEquals(FoodDonation.class, field.getType());
            assertNotEquals(Organisation.class, field.getType());
        }
    }
}
