package com.homework.seed;

/**
 * The {@code specs.seed} flag (D25): marks a {@code product} or {@code assignment} row as
 * seed content. This record is the single canonical shape — the {@link SeedFlagStamper}
 * writes it, and the admin seed/drop reads it back to find seeded content.
 *
 * <p>
 * It lives in {@code specs} (an unknown key, which {@code SpecValidator} tolerates — see
 * step 0.3), so it can be attached to a row of any kind without touching that kind's
 * declared spec type.
 */
public record SeedFlagSpec(String origin, String file) {

}
