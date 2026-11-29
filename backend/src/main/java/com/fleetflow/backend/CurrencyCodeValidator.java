package com.fleetflow.backend;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Currency;

public class CurrencyCodeValidator
        implements ConstraintValidator<CurrencyCode, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || !value.matches("[A-Z]{3}")) {
            return false;
        }
        try {
            return Currency.getInstance(value) != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
