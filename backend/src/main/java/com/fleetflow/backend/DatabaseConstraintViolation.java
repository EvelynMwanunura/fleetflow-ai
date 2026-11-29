package com.fleetflow.backend;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

final class DatabaseConstraintViolation {

    private DatabaseConstraintViolation() {
    }

    static boolean isUnique(
            DataIntegrityViolationException exception,
            String... constraintNames) {
        return hasSqlStateAndConstraint(
                exception,
                "23505",
                constraintNames);
    }

    static boolean isForeignKey(
            DataIntegrityViolationException exception,
            String... constraintNames) {
        return hasSqlStateAndConstraint(
                exception,
                "23503",
                constraintNames);
    }

    private static boolean hasSqlStateAndConstraint(
            DataIntegrityViolationException exception,
            String sqlState,
            String... constraintNames) {
        Set<String> expectedNames = Arrays.stream(constraintNames)
                .map(DatabaseConstraintViolation::normalizeConstraintName)
                .collect(Collectors.toSet());
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ConstraintViolationException violation
                    && sqlState.equals(violation.getSQLState())
                    && expectedNames.contains(normalizeConstraintName(
                            violation.getConstraintName()))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static String normalizeConstraintName(String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.replace("\"", "")
                .toLowerCase(Locale.ROOT)
                .split("\\s+", 2)[0];
        int separator = normalized.lastIndexOf('.');
        return separator >= 0
                ? normalized.substring(separator + 1)
                : normalized;
    }
}
