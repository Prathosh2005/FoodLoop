package com.foodloop.backend.request.dto;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import com.foodloop.backend.request.entity.DonationRequest;
import com.foodloop.backend.request.entity.DonationRequestStatus;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DonationRequestDtoTest {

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
    @DisplayName("CreateDonationRequest and RejectDonationRequest validation rules")
    void validateRequestDtos() {
        CreateDonationRequest valid = new CreateDonationRequest(new BigDecimal("15.00"), "Community kitchen pickup");
        assertTrue(validator.validate(valid).isEmpty());

        CreateDonationRequest zeroQty = new CreateDonationRequest(BigDecimal.ZERO, "msg");
        assertFalse(validator.validate(zeroQty).isEmpty());

        CreateDonationRequest negativeQty = new CreateDonationRequest(new BigDecimal("-1.00"), "msg");
        assertFalse(validator.validate(negativeQty).isEmpty());

        CreateDonationRequest nullQty = new CreateDonationRequest(null, "msg");
        assertFalse(validator.validate(nullQty).isEmpty());

        CreateDonationRequest longMessage = new CreateDonationRequest(new BigDecimal("5.00"), "m".repeat(501));
        assertFalse(validator.validate(longMessage).isEmpty());

        RejectDonationRequest validReject = new RejectDonationRequest("Cannot fulfil");
        assertTrue(validator.validate(validReject).isEmpty());

        RejectDonationRequest longReject = new RejectDonationRequest("r".repeat(501));
        assertFalse(validator.validate(longReject).isEmpty());
    }

    @Test
    @DisplayName("Response DTOs safely map fields without exposing JPA entities or sensitive credentials")
    void responseDtosMapSafely() {
        Organisation provider = new Organisation(
                "Grand Kitchen", OrganisationType.PROVIDER, "Desc", "secret-provider@kitchen.com",
                "+919988776655", "PROV-SECRET-1", "10 Main St", OrganisationVerificationStatus.VERIFIED
        );
        provider.setId(UUID.randomUUID());

        Organisation ngo = new Organisation(
                "Helping Hands", OrganisationType.NGO, "Desc", "secret-ngo@ngo.org",
                "+919911223344", "NGO-SECRET-1", "20 NGO Rd", OrganisationVerificationStatus.VERIFIED
        );
        ngo.setId(UUID.randomUUID());

        LocalDateTime now = LocalDateTime.now();
        FoodDonation donation = new FoodDonation(
                "Vegetable Pulao", "Fresh", FoodCategory.COOKED_MEALS,
                new BigDecimal("30.00"), QuantityUnit.KG,
                now.minusHours(1), now.plusHours(5),
                "Keep hot", "None", true, "10 Main St",
                DonationStatus.AVAILABLE, provider
        );
        donation.setId(UUID.randomUUID());

        DonationRequest entity = new DonationRequest(
                donation, ngo, new BigDecimal("12.00"), QuantityUnit.KG,
                DonationRequestStatus.PENDING, "Picking up at 5 PM", null
        );
        entity.setId(UUID.randomUUID());

        DonationRequestResponse response = DonationRequestResponse.fromEntity(entity);
        assertNotNull(response);
        assertEquals(entity.getId(), response.getId());
        assertEquals(donation.getId(), response.getFoodDonationId());
        assertEquals(provider.getId(), response.getProviderOrganisationId());
        assertEquals("Grand Kitchen", response.getProviderOrganisationName());
        assertEquals(ngo.getId(), response.getNgoOrganisationId());
        assertEquals("Helping Hands", response.getNgoOrganisationName());
        assertEquals(new BigDecimal("12.00"), response.getRequestedQuantity());
        assertEquals(DonationRequestStatus.PENDING, response.getStatus());
        assertEquals("Picking up at 5 PM", response.getMessage());
        assertNull(response.getProviderResponse());

        DonationRequestSummaryResponse summary = DonationRequestSummaryResponse.fromEntity(entity);
        assertNotNull(summary);
        assertEquals(entity.getId(), summary.getId());
        assertEquals("Helping Hands", summary.getNgoOrganisationName());
        assertEquals("Picking up at 5 PM", summary.getMessage());
        assertNull(summary.getProviderResponse());

        DonationRequest rejectedEntity = new DonationRequest(
                donation, ngo, new BigDecimal("8.00"), QuantityUnit.KG,
                DonationRequestStatus.REJECTED, "Need meals for shelter", "Kitchen closed at 4 PM"
        );
        rejectedEntity.setId(UUID.randomUUID());

        DonationRequestSummaryResponse rejectedSummary = DonationRequestSummaryResponse.fromEntity(rejectedEntity);
        assertNotNull(rejectedSummary);
        assertEquals("Need meals for shelter", rejectedSummary.getMessage());
        assertEquals("Kitchen closed at 4 PM", rejectedSummary.getProviderResponse());

        ObjectMapper objectMapper = new ObjectMapper();
        JsonNode pendingJson = objectMapper.readTree(objectMapper.writeValueAsString(summary));
        assertEquals("Picking up at 5 PM", pendingJson.path("message").asText());
        assertFalse(pendingJson.has("providerResponse"), "Null providerResponse must be omitted from JSON");

        DonationRequest noMessageEntity = new DonationRequest(
                donation, ngo, new BigDecimal("5.00"), QuantityUnit.KG,
                DonationRequestStatus.PENDING, null, null
        );
        noMessageEntity.setId(UUID.randomUUID());
        JsonNode minimalJson = objectMapper.readTree(
                objectMapper.writeValueAsString(DonationRequestSummaryResponse.fromEntity(noMessageEntity))
        );
        assertFalse(minimalJson.has("message"), "Null message must be omitted from JSON");
        assertFalse(minimalJson.has("providerResponse"), "Null providerResponse must be omitted from JSON");

        JsonNode rejectedJson = objectMapper.readTree(objectMapper.writeValueAsString(rejectedSummary));
        assertEquals("Need meals for shelter", rejectedJson.path("message").asText());
        assertEquals("Kitchen closed at 4 PM", rejectedJson.path("providerResponse").asText());

        assertNull(DonationRequestResponse.fromEntity(null));
        assertNull(DonationRequestSummaryResponse.fromEntity(null));

        for (Field field : DonationRequestSummaryResponse.class.getDeclaredFields()) {
            String name = field.getName().toLowerCase();
            assertFalse(name.contains("password"));
            assertFalse(name.contains("email"));
            assertFalse(name.contains("phone"));
            assertFalse(name.contains("registrationnumber"));
            assertNotEquals(FoodDonation.class, field.getType());
            assertNotEquals(Organisation.class, field.getType());
        }

        for (Field field : DonationRequestResponse.class.getDeclaredFields()) {
            String name = field.getName().toLowerCase();
            assertFalse(name.contains("password"));
            assertFalse(name.contains("email"));
            assertFalse(name.contains("phone"));
            assertFalse(name.contains("registrationnumber"));
            assertNotEquals(FoodDonation.class, field.getType());
            assertNotEquals(Organisation.class, field.getType());
        }
    }
}
