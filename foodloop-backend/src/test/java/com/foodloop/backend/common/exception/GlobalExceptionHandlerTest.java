package com.foodloop.backend.common.exception;

import com.foodloop.backend.common.response.ApiResponse;
import com.foodloop.backend.pickup.exception.InvalidPickupOperationException;
import com.foodloop.backend.pickup.exception.PickupConflictException;
import com.foodloop.backend.pickup.exception.PickupNotFoundException;
import com.foodloop.backend.request.exception.InsufficientDonationQuantityException;
import com.foodloop.backend.request.exception.InvalidDonationRequestException;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler exceptionHandler;

    @BeforeEach
    void setUp() {
        exceptionHandler = new GlobalExceptionHandler();
    }

    @Test
    @DisplayName("Should handle ResourceNotFoundException returning 404")
    void shouldHandleResourceNotFoundException() {
        ResourceNotFoundException ex = new ResourceNotFoundException("User", "id", "123");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleResourceNotFoundException(ex);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("User not found with id: '123'", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle HttpMessageNotReadableException returning 400")
    void shouldHandleHttpMessageNotReadableException() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("Malformed JSON", (org.springframework.http.HttpInputMessage) null);
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleHttpMessageNotReadable(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Malformed JSON request", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle DuplicateResourceException returning 409 Conflict")
    void shouldHandleDuplicateResourceException() {
        DuplicateResourceException ex = new DuplicateResourceException("Email already exists");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleDuplicateResourceException(ex);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Email already exists", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle BadCredentialsException returning 401 Unauthorized")
    void shouldHandleBadCredentialsException() {
        org.springframework.security.authentication.BadCredentialsException ex =
                new org.springframework.security.authentication.BadCredentialsException("Bad credentials");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleBadCredentialsException(ex);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Invalid email or password", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle LockedException returning 403 Forbidden")
    void shouldHandleLockedException() {
        org.springframework.security.authentication.LockedException ex =
                new org.springframework.security.authentication.LockedException("User account is locked");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleLockedException(ex);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("User account is locked", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle DisabledException returning 403 Forbidden")
    void shouldHandleDisabledException() {
        org.springframework.security.authentication.DisabledException ex =
                new org.springframework.security.authentication.DisabledException("User account is inactive");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleDisabledException(ex);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("User account is inactive", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle AccessDeniedException returning 403 Forbidden")
    void shouldHandleAccessDeniedException() {
        org.springframework.security.access.AccessDeniedException ex =
                new org.springframework.security.access.AccessDeniedException("Access denied");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleAccessDeniedException(ex);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Access denied", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle IllegalArgumentException returning 400 Bad Request")
    void shouldHandleIllegalArgumentException() {
        IllegalArgumentException ex = new IllegalArgumentException("Invalid argument value");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleIllegalArgumentException(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Invalid argument value", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle general Exception returning 500 without leaking stack traces")
    void shouldHandleGeneralException() {
        RuntimeException ex = new RuntimeException("Internal database connection error at line 42");
        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleGenericException(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("An unexpected error occurred. Please try again later.", response.getBody().getMessage());
    }

    @Test
    @DisplayName("Should handle OptimisticLockingFailureException and OptimisticLockException returning 409 Conflict")
    void shouldHandleOptimisticLockingExceptions() {
        ObjectOptimisticLockingFailureException springEx =
                new ObjectOptimisticLockingFailureException("FoodDonation", "abc-123");
        ResponseEntity<ApiResponse<Void>> springResponse = exceptionHandler.handleOptimisticLockingFailure(springEx);

        assertEquals(HttpStatus.CONFLICT, springResponse.getStatusCode());
        assertNotNull(springResponse.getBody());
        assertFalse(springResponse.getBody().isSuccess());
        assertFalse(springResponse.getBody().getMessage().contains("FoodDonation"));

        OptimisticLockException jpaEx = new OptimisticLockException("Row was updated or deleted by another transaction");
        ResponseEntity<ApiResponse<Void>> jpaResponse = exceptionHandler.handleOptimisticLockingFailure(jpaEx);

        assertEquals(HttpStatus.CONFLICT, jpaResponse.getStatusCode());
        assertNotNull(jpaResponse.getBody());
        assertFalse(jpaResponse.getBody().isSuccess());
    }

    @Test
    @DisplayName("Should handle InsufficientDonationQuantityException (409) and InvalidDonationRequestException (400)")
    void shouldHandleDonationRequestExceptions() {
        InsufficientDonationQuantityException conflictEx =
                new InsufficientDonationQuantityException("Insufficient remaining donation quantity");
        ResponseEntity<ApiResponse<Void>> conflictResponse =
                exceptionHandler.handleInsufficientDonationQuantityException(conflictEx);

        assertEquals(HttpStatus.CONFLICT, conflictResponse.getStatusCode());
        assertNotNull(conflictResponse.getBody());
        assertFalse(conflictResponse.getBody().isSuccess());
        assertTrue(conflictResponse.getBody().getMessage().contains("Insufficient"));

        InvalidDonationRequestException badRequestEx =
                new InvalidDonationRequestException("Only PENDING requests can be approved");
        ResponseEntity<ApiResponse<Void>> badRequestResponse =
                exceptionHandler.handleInvalidDonationRequestException(badRequestEx);

        assertEquals(HttpStatus.BAD_REQUEST, badRequestResponse.getStatusCode());
        assertNotNull(badRequestResponse.getBody());
        assertFalse(badRequestResponse.getBody().isSuccess());
    }

    @Test
    @DisplayName("Should handle PickupNotFoundException (404), InvalidPickupOperationException (400), and PickupConflictException (409)")
    void shouldHandlePickupExceptions() {
        PickupNotFoundException notFoundEx = new PickupNotFoundException("Pickup not found");
        ResponseEntity<ApiResponse<Void>> notFoundResponse = exceptionHandler.handleResourceNotFoundException(notFoundEx);
        assertEquals(HttpStatus.NOT_FOUND, notFoundResponse.getStatusCode());
        assertNotNull(notFoundResponse.getBody());
        assertFalse(notFoundResponse.getBody().isSuccess());

        InvalidPickupOperationException badRequestEx =
                new InvalidPickupOperationException("Scheduled pickup time must be in the future");
        ResponseEntity<ApiResponse<Void>> badRequestResponse =
                exceptionHandler.handleInvalidPickupOperationException(badRequestEx);
        assertEquals(HttpStatus.BAD_REQUEST, badRequestResponse.getStatusCode());
        assertNotNull(badRequestResponse.getBody());
        assertFalse(badRequestResponse.getBody().isSuccess());

        PickupConflictException conflictEx =
                new PickupConflictException("An active pickup already exists for this donation request");
        ResponseEntity<ApiResponse<Void>> conflictResponse =
                exceptionHandler.handlePickupConflictException(conflictEx);
        assertEquals(HttpStatus.CONFLICT, conflictResponse.getStatusCode());
        assertNotNull(conflictResponse.getBody());
        assertFalse(conflictResponse.getBody().isSuccess());
    }

    @Test
    @DisplayName("Should handle HttpRequestMethodNotSupportedException (405), NoResourceFoundException (404), and MissingServletRequestParameterException (400)")
    void shouldHandleStandardSpringMvcExceptionsConsistently() {
        ResponseEntity<ApiResponse<Void>> methodResp = exceptionHandler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("DELETE", List.of("GET", "POST"))
        );
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, methodResp.getStatusCode());
        assertNotNull(methodResp.getBody());
        assertFalse(methodResp.getBody().isSuccess());
        assertNotNull(methodResp.getBody().getTimestamp());

        ResponseEntity<ApiResponse<Void>> notFoundResp = exceptionHandler.handleNoResourceFound(
                new NoResourceFoundException(HttpMethod.GET, "/api/missing", "/api/missing")
        );
        assertEquals(HttpStatus.NOT_FOUND, notFoundResp.getStatusCode());
        assertNotNull(notFoundResp.getBody());
        assertFalse(notFoundResp.getBody().isSuccess());
        assertEquals("Resource not found", notFoundResp.getBody().getMessage());

        ResponseEntity<ApiResponse<Void>> missingParamResp = exceptionHandler.handleMissingServletRequestParameter(
                new MissingServletRequestParameterException("status", "String")
        );
        assertEquals(HttpStatus.BAD_REQUEST, missingParamResp.getStatusCode());
        assertNotNull(missingParamResp.getBody());
        assertFalse(missingParamResp.getBody().isSuccess());
        assertTrue(missingParamResp.getBody().getMessage().contains("status"));
    }

    @Test
    @DisplayName("Should map confirmed registration unique constraint violations to 409 without exposing internals, and keep unrelated DB failures at 500")
    void shouldMapRegistrationUniqueConstraintsTo409AndKeepOthersAt500() {
        for (String constraintName : List.of(
                "uk_users_email",
                "uk_organisations_email",
                "uk_organisations_reg_num",
                "uk_donation_requests_active_ngo",
                "uk_pickups_active_request"
        )) {
            org.hibernate.exception.ConstraintViolationException hibernateEx =
                    new org.hibernate.exception.ConstraintViolationException(
                            "duplicate key value violates unique constraint \"" + constraintName + "\" (leaked@mail.com)",
                            new SQLException("ERROR: duplicate key", "23505"),
                            constraintName
                    );
            DataIntegrityViolationException dive = new DataIntegrityViolationException("could not execute statement", hibernateEx);

            ResponseEntity<ApiResponse<Void>> resp = exceptionHandler.handleDataIntegrityViolation(dive);
            assertEquals(HttpStatus.CONFLICT, resp.getStatusCode());
            assertNotNull(resp.getBody());
            assertFalse(resp.getBody().isSuccess());
            assertFalse(resp.getBody().getMessage().contains(constraintName));
            assertFalse(resp.getBody().getMessage().contains("leaked@mail.com"));
            assertFalse(resp.getBody().getMessage().contains("23505"));
            assertFalse(resp.getBody().getMessage().toLowerCase().contains("sql"));
        }

        // Unrelated unique constraint must NOT be mislabeled as duplicate registration -> 500
        org.hibernate.exception.ConstraintViolationException otherUnique =
                new org.hibernate.exception.ConstraintViolationException(
                        "duplicate key on token hash",
                        new SQLException("duplicate key", "23505"),
                        "uk_pickup_verification_tokens_hash"
                );
        ResponseEntity<ApiResponse<Void>> otherResp = exceptionHandler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("other unique failure", otherUnique)
        );
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, otherResp.getStatusCode());
        assertEquals("An unexpected error occurred. Please try again later.", otherResp.getBody().getMessage());

        // Non-unique integrity violation (e.g. NOT NULL 23502) -> 500
        org.hibernate.exception.ConstraintViolationException notNullEx =
                new org.hibernate.exception.ConstraintViolationException(
                        "null value violates not-null constraint",
                        new SQLException("not-null", "23502"),
                        null
                );
        ResponseEntity<ApiResponse<Void>> notNullResp = exceptionHandler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("not null failure", notNullEx)
        );
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, notNullResp.getStatusCode());
    }
}
