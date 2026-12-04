package com.homework;

import org.springframework.core.annotation.Order;

/**
 * The single source of truth for the {@link Order @Order} values of the boot-time
 * ({@code ApplicationRunner}) steps.
 *
 * <p>
 * The startup ordering is a graph: the schema steps must run in a defined sequence before
 * the seeders, and the seeders before the Rule C orphan-file cleanup. Defining the values
 * here — instead of as literals scattered across the runner classes — keeps the graph
 * distinct (no ties), explicit, and readable in one place. Every runner annotates with
 * one of these constants rather than a raw int.
 *
 * <p>
 * Current order (ascending): {@link #PERSON_TABLE} → {@link #PRODUCT_TABLE} →
 * {@link #ASSIGNMENT_TABLE} → {@link #RECORD_TABLE} → {@link #PERF_SCHEMA} →
 * {@link #SEED} → {@link #ORPHAN_CLEANUP}.
 */
public final class StartupOrder {

	/** Person table creation (the first table in the 5-table model). */
	public static final int PERSON_TABLE = -40;

	/** Product table creation (the second table in the 5-table model). */
	public static final int PRODUCT_TABLE = -33;

	/** Assignment table creation (the third table in the 5-table model). */
	public static final int ASSIGNMENT_TABLE = -28;

	/** Record table creation (the fourth table in the 5-table model). */
	public static final int RECORD_TABLE = -27;

	/**
	 * Perf schema: the {@code perf} namespace, the {@code assignment.perf_due} generated
	 * column + b-tree, and the {@code product} subjects GIN index — after both tables
	 * exist.
	 */
	public static final int PERF_SCHEMA = -24;

	/**
	 * First-boot admin bootstrap: the guaranteed ADMIN account (the "default seeder —
	 * just the admin user"). Runs after the table migrations
	 * ({@link #PERSON_TABLE}..{@link #RECORD_TABLE}) and before the legacy content seed
	 * ({@link #SEED}).
	 */
	public static final int ADMIN_BOOTSTRAP = -10;

	/** First-boot data seeding ({@code DataInitializer}). */
	public static final int SEED = 0;

	/** Rule C orphan-file cleanup ({@code MediaIntegrityStartup}). */
	public static final int ORPHAN_CLEANUP = 1000;

	private StartupOrder() {
	}

}
