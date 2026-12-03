package com.vince.pos.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Map;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<Map<String, String>> handleValidation(ValidationException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(ApprovalRequiredException.class)
    public ResponseEntity<Map<String, String>> handleApprovalRequired(ApprovalRequiredException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", ex.getMessage(), "code", "APPROVAL_REQUIRED"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleForbidden(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", "You don't have permission to do that", "code", "FORBIDDEN"));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>> handleBadLogin(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Wrong username or password", "code", "BAD_CREDENTIALS"));
    }

    @ExceptionHandler(ApprovalFailedException.class)
    public ResponseEntity<Map<String, String>> handleApprovalFailed(ApprovalFailedException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", ex.getMessage(), "code", "APPROVAL_FAILED"));
    }

    // The database refused a write (duplicate name, row still in use, ...): say why in plain words
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException ex) {
        String detail = ex.getMostSpecificCause().getMessage();
        if (detail == null) detail = "";
        String message = "This change conflicts with existing records";
        if (detail.contains("uq_categories_name")) message = "A category with that name already exists";
        else if (detail.contains("uq_suppliers_name")) message = "A supplier with that name already exists";
        else if (detail.contains("uq_products_code")) message = "A product with that code already exists";
        else if (detail.contains("uq_product_units_name")) message = "That product already has a unit with that name";
        else if (detail.contains("idempotency_key")) message = "That request was already submitted";
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", message, "code", "DUPLICATE"));
    }

    // A record that doesn't exist (a stale link, a deleted row) is "not found", not a server error
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "That record no longer exists", "code", "NOT_FOUND"));
    }
}
