package com.homework.dto.seed;

/**
 * The current admin's active editable seeder (GET /api/seed/active). {@code id} / {@code
 * name} are {@code null} when no seeder is currently being edited. The name is surfaced
 * so the detail-page toggle tooltip can say which seeder an entity would be added to.
 */
public record SeedActiveResponse(String id, String name) {

}
