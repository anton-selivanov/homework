package com.homework.dto.seed;

/**
 * Moves a seeder between its two scopes (PUT /api/seed/packages/{id}/scope).
 * {@code scope} is {@code "public"} or {@code "private"}; the seeder id and its seeded
 * rows are unchanged.
 */
public record SeedScopeRequest(String scope) {

}
