package com.fleetflow.backend;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationFailure(
            MethodArgumentNotValidException exception) {

        Map<String, List<String>> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.computeIfAbsent(fieldError.getField(), key -> new ArrayList<>())
                    .add(fieldError.getDefaultMessage());
        }

        Map<String, Object> error = Map.of(
                "error", "Bad Request",
                "message", "Validation failed",
                "fieldErrors", fieldErrors
        );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableRequestBody(
            HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest()
                .body(Map.of(
                        "error", "Bad Request",
                        "message", "Request body is invalid."));
    }

    @ExceptionHandler(VehicleTenantSelectionRequiredException.class)
    public ResponseEntity<Map<String, String>> handleMissingVehicleTenant(
            VehicleTenantSelectionRequiredException exception) {
        return ResponseEntity.badRequest()
                .body(Map.of(
                        "error", "Bad Request",
                        "message", exception.getMessage()));
    }

    @ExceptionHandler(VehicleVersionRequiredException.class)
    public ResponseEntity<Map<String, Object>> handleMissingVehicleVersion(
            VehicleVersionRequiredException exception) {
        Map<String, Object> error = Map.of(
                "error", "Bad Request",
                "message", "Validation failed",
                "fieldErrors", Map.of(
                        "version",
                        List.of("must not be null")));

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(error);
    }

    @ExceptionHandler(StaleVehicleException.class)
    public ResponseEntity<Map<String, String>> handleStaleVehicle(
            StaleVehicleException exception) {
        Map<String, String> error = Map.of(
                "error", "Conflict",
                "message", exception.getMessage());

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(error);
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    public ResponseEntity<Map<String, String>> handleAuthenticationFailure(
            AuthenticationFailureException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "error", "Unauthorized",
                        "message", exception.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(
            AccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of(
                        "error", "Forbidden",
                        "message", exception.getMessage()));
    }

    @ExceptionHandler({
            ResourceConflictException.class,
            DuplicateVehicleException.class
    })
    public ResponseEntity<Map<String, String>> handleResourceConflict(
            RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                        "error", "Conflict",
                        "message", exception.getMessage()));
    }

    @ExceptionHandler({
            InvalidInvitationException.class
    })
    public ResponseEntity<Map<String, String>> handleBadRequest(
            RuntimeException exception) {
        return ResponseEntity.badRequest()
                .body(Map.of(
                        "error", "Bad Request",
                        "message", exception.getMessage()));
    }

    @ExceptionHandler({
            ResourceNotFoundException.class,
            VehicleNotFoundException.class
    })
    public ResponseEntity<Map<String, String>> handleNotFound(
            RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of(
                        "error", "Not Found",
                        "message", exception.getMessage()));
    }
}