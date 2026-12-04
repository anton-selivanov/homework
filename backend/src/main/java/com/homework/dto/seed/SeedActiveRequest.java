package com.homework.dto.seed;

/**
 * Sets the current admin's active editable seeder (PUT /api/seed/active). A non-blank
 * {@code id} names the seeder to make active (it must exist); a null / blank value clears
 * the active seeder.
 */
public record SeedActiveRequest(String id) {

}
