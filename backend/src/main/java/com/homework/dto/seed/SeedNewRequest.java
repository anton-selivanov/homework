package com.homework.dto.seed;

/**
 * Creates a fresh seeder (POST /api/seed/packages/new). {@code name} is the visible name;
 * {@code scope} is optional — {@code "public"} or {@code "private"} (default private,
 * since new seeders should stay out of git until the admin says otherwise).
 */
public record SeedNewRequest(String name, String scope) {

}
