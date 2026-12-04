package com.foodloop.backend.donation.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DonationEnumsTest {

    @Test
    @DisplayName("FoodCategory should contain all expected enum values")
    void foodCategoryShouldContainAllExpectedValues() {
        FoodCategory[] values = FoodCategory.values();
        assertEquals(8, values.length);
        assertNotNull(FoodCategory.valueOf("COOKED_MEALS"));
        assertNotNull(FoodCategory.valueOf("BAKERY"));
        assertNotNull(FoodCategory.valueOf("FRUITS"));
        assertNotNull(FoodCategory.valueOf("VEGETABLES"));
        assertNotNull(FoodCategory.valueOf("DAIRY"));
        assertNotNull(FoodCategory.valueOf("PACKAGED_FOOD"));
        assertNotNull(FoodCategory.valueOf("BEVERAGES"));
        assertNotNull(FoodCategory.valueOf("OTHER"));
    }

    @Test
    @DisplayName("QuantityUnit should contain all expected enum values")
    void quantityUnitShouldContainAllExpectedValues() {
        QuantityUnit[] values = QuantityUnit.values();
        assertEquals(5, values.length);
        assertNotNull(QuantityUnit.valueOf("KG"));
        assertNotNull(QuantityUnit.valueOf("LITRE"));
        assertNotNull(QuantityUnit.valueOf("PORTION"));
        assertNotNull(QuantityUnit.valueOf("PACKET"));
        assertNotNull(QuantityUnit.valueOf("BOX"));
    }

    @Test
    @DisplayName("DonationStatus should contain all expected enum values")
    void donationStatusShouldContainAllExpectedValues() {
        DonationStatus[] values = DonationStatus.values();
        assertEquals(6, values.length);
        assertNotNull(DonationStatus.valueOf("DRAFT"));
        assertNotNull(DonationStatus.valueOf("AVAILABLE"));
        assertNotNull(DonationStatus.valueOf("FULLY_RESERVED"));
        assertNotNull(DonationStatus.valueOf("EXPIRED"));
        assertNotNull(DonationStatus.valueOf("CANCELLED"));
        assertNotNull(DonationStatus.valueOf("COMPLETED"));
    }

    @Test
    @DisplayName("DonationStatus should permit valid lifecycle transitions")
    void shouldPermitValidTransitions() {
        assertTrue(DonationStatus.DRAFT.canTransitionTo(DonationStatus.AVAILABLE));
        assertTrue(DonationStatus.DRAFT.canTransitionTo(DonationStatus.CANCELLED));

        assertTrue(DonationStatus.AVAILABLE.canTransitionTo(DonationStatus.FULLY_RESERVED));
        assertTrue(DonationStatus.AVAILABLE.canTransitionTo(DonationStatus.EXPIRED));
        assertTrue(DonationStatus.AVAILABLE.canTransitionTo(DonationStatus.CANCELLED));

        assertTrue(DonationStatus.FULLY_RESERVED.canTransitionTo(DonationStatus.AVAILABLE));
        assertTrue(DonationStatus.FULLY_RESERVED.canTransitionTo(DonationStatus.COMPLETED));
        assertTrue(DonationStatus.FULLY_RESERVED.canTransitionTo(DonationStatus.EXPIRED));
        assertTrue(DonationStatus.FULLY_RESERVED.canTransitionTo(DonationStatus.CANCELLED));
    }

    @Test
    @DisplayName("DonationStatus should disallow invalid or terminal transitions")
    void shouldDisallowInvalidTransitions() {
        assertFalse(DonationStatus.DRAFT.canTransitionTo(DonationStatus.COMPLETED));
        assertFalse(DonationStatus.DRAFT.canTransitionTo(DonationStatus.FULLY_RESERVED));
        assertFalse(DonationStatus.DRAFT.canTransitionTo(DonationStatus.EXPIRED));
        assertFalse(DonationStatus.DRAFT.canTransitionTo(DonationStatus.DRAFT));

        assertFalse(DonationStatus.AVAILABLE.canTransitionTo(DonationStatus.DRAFT));
        assertFalse(DonationStatus.AVAILABLE.canTransitionTo(DonationStatus.COMPLETED));

        assertTrue(DonationStatus.EXPIRED.isTerminal());
        assertTrue(DonationStatus.CANCELLED.isTerminal());
        assertTrue(DonationStatus.COMPLETED.isTerminal());

        for (DonationStatus target : DonationStatus.values()) {
            assertFalse(DonationStatus.EXPIRED.canTransitionTo(target));
            assertFalse(DonationStatus.CANCELLED.canTransitionTo(target));
            assertFalse(DonationStatus.COMPLETED.canTransitionTo(target));
        }

        assertFalse(DonationStatus.DRAFT.canTransitionTo(null));
    }
}
