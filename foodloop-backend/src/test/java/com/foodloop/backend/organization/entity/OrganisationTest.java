package com.foodloop.backend.organization.entity;

import com.foodloop.backend.organization.exception.InvalidOrganisationOperationException;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.entity.UserRole;
import com.foodloop.backend.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrganisationTest {

    private static final LocalDateTime DECISION_TIME = LocalDateTime.of(2026, 12, 10, 12, 0);

    private Organisation buildPendingOrg(OrganisationType type) {
        Organisation org = new Organisation(
                "City Food Pantry",
                type,
                "Neighborhood pantry",
                "info@cityfoodpantry.org",
                "+919988776655",
                "PANTRY-REG-101",
                "10 Main Street",
                OrganisationVerificationStatus.PENDING
        );
        ReflectionTestUtils.setField(org, "id", UUID.randomUUID());
        return org;
    }

    private User buildPlatformAdmin(UserStatus status) {
        User admin = new User(
                "Platform",
                "Admin",
                "admin@foodloop.local",
                "encoded",
                "555-0001",
                UserRole.PLATFORM_ADMIN,
                status,
                null
        );
        ReflectionTestUtils.setField(admin, "id", UUID.randomUUID());
        return admin;
    }

    @Test
    @DisplayName("Should create Organisation with default PENDING verification status")
    void shouldCreateOrganisationWithDefaults() {
        Organisation org = new Organisation();
        org.setName("Grand Hotel & Kitchens");
        org.setType(OrganisationType.PROVIDER);
        org.setDescription("Luxury hotel donating surplus catering food");
        org.setEmail("kitchen@grandhotel.com");
        org.setPhoneNumber("+918023456789");
        org.setRegistrationNumber("HOTEL-REG-2026-99");
        org.setAddress("42 Ocean Boulevard, Central District");

        assertEquals("Grand Hotel & Kitchens", org.getName());
        assertEquals(OrganisationType.PROVIDER, org.getType());
        assertEquals("kitchen@grandhotel.com", org.getEmail());
        assertEquals("HOTEL-REG-2026-99", org.getRegistrationNumber());
        assertEquals(OrganisationVerificationStatus.PENDING, org.getVerificationStatus());
    }

    @Test
    @DisplayName("PENDING -> VERIFIED succeeds, sets verifiedAt/reviewedAt/reviewedBy, and preserves immutable identity")
    void pendingToVerifiedSucceeds() {
        Organisation org = buildPendingOrg(OrganisationType.NGO);
        UUID originalId = org.getId();
        User admin = buildPlatformAdmin(UserStatus.ACTIVE);

        org.applyVerificationDecision(
                OrganisationVerificationStatus.VERIFIED,
                admin,
                "  Documents verified  ",
                DECISION_TIME
        );

        assertEquals(originalId, org.getId());
        assertEquals(OrganisationType.NGO, org.getType());
        assertEquals("PANTRY-REG-101", org.getRegistrationNumber());
        assertEquals(OrganisationVerificationStatus.VERIFIED, org.getVerificationStatus());
        assertEquals(DECISION_TIME, org.getVerifiedAt());
        assertEquals(DECISION_TIME, org.getReviewedAt());
        assertSame(admin, org.getReviewedBy());
        assertEquals("Documents verified", org.getReviewReason());
        assertTrue(org.canParticipateInOperations());
    }

    @Test
    @DisplayName("PENDING -> REJECTED succeeds with nonblank reason and leaves verifiedAt null")
    void pendingToRejectedSucceedsWithReason() {
        Organisation org = buildPendingOrg(OrganisationType.PROVIDER);
        User admin = buildPlatformAdmin(UserStatus.ACTIVE);

        org.applyVerificationDecision(
                OrganisationVerificationStatus.REJECTED,
                admin,
                "  Invalid registration document  ",
                DECISION_TIME
        );

        assertEquals(OrganisationVerificationStatus.REJECTED, org.getVerificationStatus());
        assertNull(org.getVerifiedAt());
        assertEquals(DECISION_TIME, org.getReviewedAt());
        assertSame(admin, org.getReviewedBy());
        assertEquals("Invalid registration document", org.getReviewReason());
        assertFalse(org.canParticipateInOperations());
    }

    @Test
    @DisplayName("Blank/null rejection reason and invalid transitions fail with InvalidOrganisationOperationException")
    void invalidTransitionsAndBlankReasonFail() {
        User admin = buildPlatformAdmin(UserStatus.ACTIVE);

        Organisation pending1 = buildPendingOrg(OrganisationType.NGO);
        assertThrows(InvalidOrganisationOperationException.class, () ->
                pending1.applyVerificationDecision(OrganisationVerificationStatus.REJECTED, admin, "   ", DECISION_TIME)
        );
        assertThrows(InvalidOrganisationOperationException.class, () ->
                pending1.applyVerificationDecision(OrganisationVerificationStatus.REJECTED, admin, null, DECISION_TIME)
        );

        // Same-state PENDING -> PENDING rejected
        assertThrows(InvalidOrganisationOperationException.class, () ->
                pending1.applyVerificationDecision(OrganisationVerificationStatus.PENDING, admin, null, DECISION_TIME)
        );

        // VERIFIED -> REJECTED rejected
        pending1.applyVerificationDecision(OrganisationVerificationStatus.VERIFIED, admin, null, DECISION_TIME);
        assertThrows(InvalidOrganisationOperationException.class, () ->
                pending1.applyVerificationDecision(OrganisationVerificationStatus.REJECTED, admin, "Too late", DECISION_TIME)
        );

        // REJECTED -> VERIFIED rejected
        Organisation rejected = buildPendingOrg(OrganisationType.PROVIDER);
        rejected.applyVerificationDecision(OrganisationVerificationStatus.REJECTED, admin, "Missing proof", DECISION_TIME);
        assertThrows(InvalidOrganisationOperationException.class, () ->
                rejected.applyVerificationDecision(OrganisationVerificationStatus.VERIFIED, admin, null, DECISION_TIME)
        );

        // SUSPENDED -> VERIFIED rejected
        Organisation suspended = new Organisation(
                "Suspended Kitchen", OrganisationType.PROVIDER, "Desc", "susp@org.com",
                "123", "REG-S", "Addr", OrganisationVerificationStatus.SUSPENDED
        );
        assertThrows(InvalidOrganisationOperationException.class, () ->
                suspended.applyVerificationDecision(OrganisationVerificationStatus.VERIFIED, admin, null, DECISION_TIME)
        );
    }

    @Test
    @DisplayName("Non-admin or inactive/locked reviewers are rejected by domain decision guard")
    void invalidReviewersRejected() {
        Organisation org = buildPendingOrg(OrganisationType.PROVIDER);
        User lockedAdmin = buildPlatformAdmin(UserStatus.LOCKED);
        User inactiveAdmin = buildPlatformAdmin(UserStatus.INACTIVE);
        User orgUser = new User(
                "Org", "Admin", "oa@org.com", "pw", "123",
                UserRole.ORGANIZATION_ADMIN, UserStatus.ACTIVE, org
        );
        ReflectionTestUtils.setField(orgUser, "id", UUID.randomUUID());

        assertThrows(InvalidOrganisationOperationException.class, () ->
                org.applyVerificationDecision(OrganisationVerificationStatus.VERIFIED, lockedAdmin, null, DECISION_TIME)
        );
        assertThrows(InvalidOrganisationOperationException.class, () ->
                org.applyVerificationDecision(OrganisationVerificationStatus.VERIFIED, inactiveAdmin, null, DECISION_TIME)
        );
        assertThrows(InvalidOrganisationOperationException.class, () ->
                org.applyVerificationDecision(OrganisationVerificationStatus.VERIFIED, orgUser, null, DECISION_TIME)
        );
    }

    @Test
    @DisplayName("Should verify entity equality based on BaseEntity ID contract")
    void shouldVerifyEqualsAndHashCode() {
        UUID id = UUID.randomUUID();
        Organisation o1 = new Organisation();
        o1.setId(id);
        Organisation o2 = new Organisation();
        o2.setId(id);

        assertEquals(o1, o2);
        assertEquals(o1.hashCode(), o2.hashCode());
    }
}
