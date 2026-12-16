package com.foodloop.backend.auth.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;

/**
 * Bean Validation validator measuring UTF-8 byte length of a string.
 */
public class Utf8ByteSizeValidator implements ConstraintValidator<Utf8ByteSize, String> {

    private int min;
    private int max;

    @Override
    public void initialize(Utf8ByteSize constraintAnnotation) {
        this.min = Math.max(0, constraintAnnotation.min());
        this.max = constraintAnnotation.max();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        int byteLength = value.getBytes(StandardCharsets.UTF_8).length;
        return byteLength >= min && byteLength <= max;
    }
}
