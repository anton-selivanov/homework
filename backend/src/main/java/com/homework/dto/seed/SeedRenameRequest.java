package com.homework.dto.seed;

/**
 * Renames a seeder's visible name (PUT /api/seed/packages/{id}/rename). The seeder id
 * (its file name + seed-flag key) is unchanged — only the display name.
 */
public record SeedRenameRequest(String name) {

}
