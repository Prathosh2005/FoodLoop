package com.foodloop.backend.verification.repository;

import com.foodloop.backend.verification.entity.CollectionVerification;
import com.foodloop.backend.verification.entity.PickupVerificationToken;
import jakarta.persistence.CascadeType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CollectionVerificationRepositoryTest {

    @Test
    @DisplayName("PickupVerificationToken defines unique token_hash, @Version, and no cascade delete")
    void shouldValidatePickupVerificationTokenEntityConstraints() throws NoSuchFieldException {
        Table table = PickupVerificationToken.class.getAnnotation(Table.class);
        assertNotNull(table);
        assertEquals("pickup_verification_tokens", table.name());
        assertTrue(Arrays.stream(table.uniqueConstraints())
                .map(UniqueConstraint::name)
                .anyMatch("uk_pickup_verification_tokens_hash"::equals));

        Field versionField = PickupVerificationToken.class.getDeclaredField("version");
        assertNotNull(versionField.getAnnotation(Version.class));

        ManyToOne pickupRel = PickupVerificationToken.class.getDeclaredField("pickup").getAnnotation(ManyToOne.class);
        ManyToOne userRel = PickupVerificationToken.class.getDeclaredField("issuedByUser").getAnnotation(ManyToOne.class);
        assertEquals(0, pickupRel.cascade().length);
        assertEquals(0, userRel.cascade().length);
    }

    @Test
    @DisplayName("CollectionVerification enforces @OneToOne uniqueness without redundant @Table constraints, @Version, and zero cascade deletion")
    void shouldValidateCollectionVerificationEntityConstraints() throws NoSuchFieldException {
        Table table = CollectionVerification.class.getAnnotation(Table.class);
        assertNotNull(table);
        assertEquals("collection_verifications", table.name());
        assertEquals(0, table.uniqueConstraints().length,
                "@OneToOne associations already generate unique constraints without duplicate @Table(uniqueConstraints)");

        assertNotNull(CollectionVerification.class.getDeclaredField("version").getAnnotation(Version.class));

        OneToOne pickupRel = CollectionVerification.class.getDeclaredField("pickup").getAnnotation(OneToOne.class);
        OneToOne tokenRel = CollectionVerification.class.getDeclaredField("verificationToken").getAnnotation(OneToOne.class);
        assertNotNull(pickupRel);
        assertNotNull(tokenRel);
        assertFalse(pickupRel.optional());
        assertFalse(tokenRel.optional());
        assertEquals(0, pickupRel.cascade().length);
        assertEquals(0, tokenRel.cascade().length);
        assertEquals(0, CollectionVerification.class.getDeclaredField("verifiedByUser").getAnnotation(ManyToOne.class).cascade().length);
        assertEquals(0, CollectionVerification.class.getDeclaredField("ngoOrganisation").getAnnotation(ManyToOne.class).cascade().length);
        assertEquals(0, CollectionVerification.class.getDeclaredField("providerOrganisation").getAnnotation(ManyToOne.class).cascade().length);
    }

    @Test
    @DisplayName("PickupVerificationTokenRepository defines scalar preflight projection and pessimistic lock queries")
    void shouldValidateRepositoryContracts() throws NoSuchMethodException {
        Method scalarPreflight = PickupVerificationTokenRepository.class.getMethod("findReferenceByTokenHash", String.class);
        Query preflightQuery = scalarPreflight.getAnnotation(Query.class);
        assertNotNull(preflightQuery);
        assertNull(scalarPreflight.getAnnotation(Lock.class));
        assertNull(scalarPreflight.getAnnotation(EntityGraph.class));
        assertTrue(scalarPreflight.getGenericReturnType().getTypeName().contains(PickupVerificationTokenReference.class.getName()));
        assertFalse(preflightQuery.value().contains("JOIN FETCH"));

        Method lockById = PickupVerificationTokenRepository.class.getMethod("findByIdForUpdate", UUID.class);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockById.getAnnotation(Lock.class).value());

        Method lockActive = PickupVerificationTokenRepository.class.getMethod("findActiveByPickupIdForUpdate", UUID.class);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockActive.getAnnotation(Lock.class).value());

        assertEquals(boolean.class, CollectionVerificationRepository.class.getMethod("existsByPickupId", UUID.class).getReturnType());
    }
}
