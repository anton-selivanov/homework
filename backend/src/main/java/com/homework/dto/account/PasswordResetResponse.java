package com.homework.dto.account;

/**
 * Response DTO for an admin-initiated password reset.
 */
public record PasswordResetResponse(boolean success, String message) {
}
