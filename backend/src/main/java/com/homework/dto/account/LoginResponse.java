package com.homework.dto.account;

/**
 * Response DTO for user login: the account summary plus the JWT to send as
 * {@code Authorization: Bearer <token>} on subsequent requests.
 */
public record LoginResponse(Long id, String username, String email, String role, boolean parent, String token) {
}
