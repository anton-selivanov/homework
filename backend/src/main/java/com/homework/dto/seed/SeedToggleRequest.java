package com.homework.dto.seed;

/**
 * Toggles one entity in / out of a seeder (POST /api/seed/packages/{id}/toggle).
 * {@code kind} is the entity's type
 * ({@code post | subject | occasion | quiz | errand | user}); {@code id} addresses the
 * <em>live</em> entity (for capture on add), while {@code name} (its title / username)
 * addresses the <em>stored</em> seed row (for removal + the membership check) — the seed
 * stores entities by name, so remove / membership key on the name and add keys on the id.
 * {@code add} adds the entity (capturing its forward closure) when true, removes it (and
 * prunes orphaned forward refs) when false.
 */
public record SeedToggleRequest(String kind, String id, String name, boolean add) {

}
