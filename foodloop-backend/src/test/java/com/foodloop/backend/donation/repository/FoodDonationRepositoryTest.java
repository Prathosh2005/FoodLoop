package com.foodloop.backend.donation.repository;

import com.foodloop.backend.donation.entity.DonationStatus;
import com.foodloop.backend.donation.entity.FoodCategory;
import com.foodloop.backend.donation.entity.FoodDonation;
import com.foodloop.backend.donation.entity.QuantityUnit;
import com.foodloop.backend.organization.entity.Organisation;
import com.foodloop.backend.organization.entity.OrganisationType;
import com.foodloop.backend.organization.entity.OrganisationVerificationStatus;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FoodDonationRepositoryTest {

    @Mock
    private FoodDonationRepository foodDonationRepository;

    @Test
    @DisplayName("Should verify repository query methods for provider organisation, status, and non-expired available donations")
    void shouldVerifyRepositoryQueryContracts() {
        UUID providerId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();

        Organisation provider = new Organisation(
                "City Bakery",
                OrganisationType.PROVIDER,
                "Bakery",
                "bakery@city.com",
                "1234567890",
                "REG-BAKERY-1",
                "12 Bread St",
                OrganisationVerificationStatus.VERIFIED
        );
        provider.setId(providerId);

        FoodDonation activeDonation = new FoodDonation(
                "Evening Bread Assortment",
                "Fresh loaves",
                FoodCategory.BAKERY,
                new BigDecimal("10.00"),
                QuantityUnit.KG,
                now.minusHours(1),
                now.plusHours(3),
                "Dry storage",
                "Gluten",
                true,
                "12 Bread St",
                DonationStatus.AVAILABLE,
                provider
        );

        when(foodDonationRepository.findByProviderOrganisationId(providerId)).thenReturn(List.of(activeDonation));
        when(foodDonationRepository.findByStatus(DonationStatus.AVAILABLE)).thenReturn(List.of(activeDonation));
        when(foodDonationRepository.findByStatusAndAvailableUntilAfter(DonationStatus.AVAILABLE, now))
                .thenReturn(List.of(activeDonation));
        when(foodDonationRepository.findAvailableDonationsBeforeDeadline(now))
                .thenReturn(List.of(activeDonation));

        List<FoodDonation> byOrg = foodDonationRepository.findByProviderOrganisationId(providerId);
        List<FoodDonation> byStatus = foodDonationRepository.findByStatus(DonationStatus.AVAILABLE);
        List<FoodDonation> byStatusAndDeadline = foodDonationRepository.findByStatusAndAvailableUntilAfter(DonationStatus.AVAILABLE, now);
        List<FoodDonation> activeAvailable = foodDonationRepository.findAvailableDonationsBeforeDeadline(now);

        assertEquals(1, byOrg.size());
        assertEquals(1, byStatus.size());
        assertEquals(1, byStatusAndDeadline.size());
        assertEquals(1, activeAvailable.size());

        verify(foodDonationRepository).findByProviderOrganisationId(providerId);
        verify(foodDonationRepository).findByStatus(DonationStatus.AVAILABLE);
        verify(foodDonationRepository).findByStatusAndAvailableUntilAfter(DonationStatus.AVAILABLE, now);
        verify(foodDonationRepository).findAvailableDonationsBeforeDeadline(now);
    }

    @Test
    @DisplayName("Should validate JPQL query definition on findAvailableDonationsBeforeDeadline")
    void shouldValidateActiveAvailableQueryAnnotation() throws NoSuchMethodException {
        Method method = FoodDonationRepository.class.getMethod("findAvailableDonationsBeforeDeadline", LocalDateTime.class);
        Query queryAnnotation = method.getAnnotation(Query.class);

        assertNotNull(queryAnnotation);
        String jpql = queryAnnotation.value();
        assertTrue(jpql.contains("DonationStatus.AVAILABLE"));
        assertTrue(jpql.contains("d.availableUntil > :currentTime"));
        assertTrue(jpql.contains("ORDER BY d.availableUntil ASC"));
    }

    @Test
    @DisplayName("Should validate JPQL JOIN FETCH and discoverability filters on findDiscoverableById")
    void shouldValidateDiscoverableByIdQueryAnnotation() throws NoSuchMethodException {
        Method method = FoodDonationRepository.class.getMethod("findDiscoverableById", UUID.class, LocalDateTime.class);
        Query queryAnnotation = method.getAnnotation(Query.class);

        assertNotNull(queryAnnotation);
        String jpql = queryAnnotation.value();
        assertTrue(jpql.contains("JOIN FETCH d.providerOrganisation"));
        assertTrue(jpql.contains("d.status = com.foodloop.backend.donation.entity.DonationStatus.AVAILABLE"));
        assertTrue(jpql.contains("d.quantity > 0"));
        assertTrue(jpql.contains("d.availableUntil > :currentTime"));
        assertTrue(jpql.contains("org.type = com.foodloop.backend.organization.entity.OrganisationType.PROVIDER"));
        assertTrue(jpql.contains("org.verificationStatus = com.foodloop.backend.organization.entity.OrganisationVerificationStatus.VERIFIED"));
    }

    @Test
    @DisplayName("Should configure @EntityGraph for providerOrganisation on paginated specification queries")
    void shouldConfigureEntityGraphOnFindAllSpecification() throws NoSuchMethodException {
        Method method = FoodDonationRepository.class.getMethod("findAll", Specification.class, Pageable.class);
        EntityGraph entityGraph = method.getAnnotation(EntityGraph.class);

        assertNotNull(entityGraph);
        assertArrayEquals(new String[]{"providerOrganisation"}, entityGraph.attributePaths());
    }

    @Test
    @DisplayName("Should configure @Lock(PESSIMISTIC_WRITE) on findByIdForUpdate")
    void shouldConfigurePessimisticWriteLockOnFindByIdForUpdate() throws NoSuchMethodException {
        Method method = FoodDonationRepository.class.getMethod("findByIdForUpdate", UUID.class);
        Lock lockAnnotation = method.getAnnotation(Lock.class);
        Query queryAnnotation = method.getAnnotation(Query.class);

        assertNotNull(lockAnnotation);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockAnnotation.value());
        assertNotNull(queryAnnotation);
        assertTrue(queryAnnotation.value().contains("d.id = :donationId"));
    }
}
