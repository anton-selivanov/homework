package com.homework.dto.seed;

/**
 * The outcome of an admin seed/drop action: which operation ran and how many rows it
 * touched — the rows flagged in {@code specs.seed} on a {@code run}, the flagged rows
 * removed on a {@code drop}.
 *
 * @param operation which action ran: {@code "seed"} (content applied) or {@code "drop"}
 * (seeded content removed)
 * @param rows how many rows the action touched
 */
public record SeedResult(String operation, long rows) {

}
