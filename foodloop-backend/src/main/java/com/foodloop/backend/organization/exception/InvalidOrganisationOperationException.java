package com.foodloop.backend.organization.exception;

/**
 * Thrown when an administrative operation on an Organisation violates lifecycle
 * transition rules or validation constraints.
 */
public class InvalidOrganisationOperationException extends RuntimeException {

    public InvalidOrganisationOperationException(String message) {
        super(message);
    }

    public InvalidOrganisationOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
