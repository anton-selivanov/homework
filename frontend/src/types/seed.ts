/**
 * The outcome of an admin seed/drop action on a seeder
 * (POST /api/seed/packages/{id}/run | /drop).
 */
export interface SeedResult {
  /** Which action ran: 'seed' (content applied) or 'drop' (seeded content removed). */
  operation: 'seed' | 'drop';
  /** How many rows the action touched (flagged on a seed run, removed on a drop). */
  rows: number;
}

/**
 * A list-row view of a seeder (GET /api/seed/packages) — the admin's per-seeder card.
 * A seeder is a self-contained JSON bundle on the server the admin can run / drop /
 * import / export.
 */
export interface SeedPackageSummary {
  /** The seeder id (its JSON file name base, e.g. 'example'). */
  id: string;
  /** Human-readable name (e.g. 'Example classroom'). */
  name: string;
  /** What the seeder applies (shown under its name). */
  description: string;
  /**
   * How many rows this seeder's content occupies right now (its `specs.seed`-flagged
   * rows) — 0 when it has seeded no content. The "seeded" chip shows it and the 🧹
   * drop is disabled at 0 (a drop would have nothing to remove).
   */
  seededRows: number;
  /**
   * The seeder's accounts that already exist (matched by login). Accounts are never
   * flagged or dropped — presence IS their seeded state.
   */
  seededUsers: number;
  /**
   * How many entities the seeder currently carries (users + subjects + posts +
   * occasions + errands + quizzes) — the count chip the seeders card shows. 0 for an
   * empty seeder the admin just created.
   */
  entityCount: number;
  /**
   * Whether this seeder is the admin's currently active-editable target (the one the
   * detail-page 🌱 toggle writes into). At most one seeder is active at a time.
   */
  active: boolean;
  /**
   * Which folder the seeder lives in: 'public' (committed to git and shareable) or
   * 'private' (kept local, e.g. the family seeder with real accounts). New / imported
   * seeders default to 'private'; the admin moves one to the other via the scope control.
   */
  scope: 'public' | 'private';
}

/**
 * A seeder's captured members (GET /api/seed/packages/{id}/members) — the per-kind keys
 * (subjects by name, users by login, posts/occasions/errands/quizzes by title) that the
 * detail-page 🌱 toggle reads to know whether an entity is already in the seeder.
 */
export interface SeedMembers {
  subjects: string[];
  users: string[];
  posts: string[];
  occasions: string[];
  errands: string[];
  quizzes: string[];
}

/**
 * The admin's active editable seeder (GET/PUT /api/seed/active). `id` (and `name`) are
 * null when no seeder is currently being edited.
 */
export interface SeedActive {
  id: string | null;
  name: string | null;
}
