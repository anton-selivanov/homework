package com.homework.service.audit;

import java.util.List;

/**
 * The vocabulary of auditable actions recorded by {@link AuditService}.
 *
 * <p>
 * This is the single source of truth for audit action names: services reference these
 * constants instead of raw string literals, so the vocabulary lives in one place and a
 * typo can never slip into a log entry. Each constant value is the exact string persisted
 * in {@code AuditLog.action} — the service unit tests independently pin those values, so
 * renaming one here is caught.
 *
 * <p>
 * The full list of audited actions and their transaction semantics are documented in
 * {@code backend/ARCHITECTURE.md} ("Audit Logging").
 */
public final class AuditAction {

	// Authentication
	public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";

	public static final String LOGIN_FAILED = "LOGIN_FAILED";

	public static final String PASSWORD_RESET_BY_ADMIN = "PASSWORD_RESET_BY_ADMIN";

	public static final String USER_CREATE = "USER_CREATE";

	public static final String USER_UPDATE = "USER_UPDATE";

	public static final String USER_PASSWORD_RESET = "USER_PASSWORD_RESET";

	// Posts
	public static final String POST_CREATE = "POST_CREATE";

	public static final String POST_UPDATE = "POST_UPDATE";

	public static final String POST_DELETE = "POST_DELETE";

	// Post media
	public static final String POST_MEDIA_UPLOAD = "POST_MEDIA_UPLOAD";

	public static final String POST_MEDIA_ALT_UPDATE = "POST_MEDIA_ALT_UPDATE";

	public static final String POST_MEDIA_DELETE = "POST_MEDIA_DELETE";

	public static final String POST_MEDIA_DELETE_ALL = "POST_MEDIA_DELETE_ALL";

	// Subjects
	public static final String SUBJECT_CREATE = "SUBJECT_CREATE";

	public static final String SUBJECT_UPDATE = "SUBJECT_UPDATE";

	public static final String SUBJECT_DELETE = "SUBJECT_DELETE";

	// Personal settings
	public static final String SETTINGS_UPDATE = "SETTINGS_UPDATE";

	// Occasions
	public static final String OCCASION_CREATE = "OCCASION_CREATE";

	public static final String OCCASION_UPDATE = "OCCASION_UPDATE";

	public static final String OCCASION_DELETE = "OCCASION_DELETE";

	// Errands (SIMPLE / QUIZ / HABIT) + their tasks
	public static final String ERRAND_CREATE = "ERRAND_CREATE";

	public static final String ERRAND_UPDATE = "ERRAND_UPDATE";

	public static final String ERRAND_DELETE = "ERRAND_DELETE";

	public static final String ERRAND_TASK_ADD = "ERRAND_TASK_ADD";

	public static final String ERRAND_TASK_UPDATE = "ERRAND_TASK_UPDATE";

	public static final String ERRAND_TASK_DELETE = "ERRAND_TASK_DELETE";

	public static final String ERRAND_QUIZ_LINK = "ERRAND_QUIZ_LINK";

	public static final String ERRAND_QUIZ_SUBMIT = "ERRAND_QUIZ_SUBMIT";

	public static final String ERRAND_HABIT_COMPLETE = "ERRAND_HABIT_COMPLETE";

	public static final String ERRAND_ARCHIVE = "ERRAND_ARCHIVE";

	public static final String ERRAND_UNARCHIVE = "ERRAND_UNARCHIVE";

	public static final String ERRAND_REPORT_UPDATE = "ERRAND_REPORT_UPDATE";

	// Quiz pools + their questions (question bank authoring)
	public static final String POOL_CREATE = "POOL_CREATE";

	public static final String POOL_UPDATE = "POOL_UPDATE";

	public static final String POOL_DELETE = "POOL_DELETE";

	public static final String POOL_QUESTION_ADD = "POOL_QUESTION_ADD";

	public static final String POOL_QUESTION_UPDATE = "POOL_QUESTION_UPDATE";

	public static final String POOL_QUESTION_DELETE = "POOL_QUESTION_DELETE";

	// Media self-heal (data integrity)
	public static final String MEDIA_FILE_PRUNE = "MEDIA_FILE_PRUNE";

	public static final String MEDIA_CONTENT_PRUNE = "MEDIA_CONTENT_PRUNE";

	public static final String MEDIA_ORPHAN_FILE_CLEANUP = "MEDIA_ORPHAN_FILE_CLEANUP";

	// Seed data (the admin's per-seeder run / drop)
	public static final String SEED_RUN = "SEED_RUN";

	public static final String SEED_DROP = "SEED_DROP";

	// Seed editing (the admin's create / modify / capture surface)
	public static final String SEED_CREATE = "SEED_CREATE";

	public static final String SEED_COPY = "SEED_COPY";

	public static final String SEED_RENAME = "SEED_RENAME";

	public static final String SEED_MOVE = "SEED_MOVE";

	public static final String SEED_DELETE = "SEED_DELETE";

	public static final String SEED_ACTIVE = "SEED_ACTIVE";

	public static final String SEED_ADD = "SEED_ADD";

	public static final String SEED_REMOVE = "SEED_REMOVE";

	/**
	 * Every audited action name, in the order declared above. The admin log view serves
	 * this as its filter vocabulary ({@code GET /api/audit/actions}), so the client never
	 * hard-codes the names and can never drift from the trail they filter.
	 */
	public static List<String> all() {
		return List.of(LOGIN_SUCCESS, LOGIN_FAILED, PASSWORD_RESET_BY_ADMIN, USER_CREATE, USER_UPDATE,
				USER_PASSWORD_RESET, POST_CREATE, POST_UPDATE, POST_DELETE, POST_MEDIA_UPLOAD, POST_MEDIA_ALT_UPDATE,
				POST_MEDIA_DELETE, POST_MEDIA_DELETE_ALL, SUBJECT_CREATE, SUBJECT_UPDATE, SUBJECT_DELETE,
				SETTINGS_UPDATE, OCCASION_CREATE, OCCASION_UPDATE, OCCASION_DELETE, ERRAND_CREATE, ERRAND_UPDATE,
				ERRAND_DELETE, ERRAND_TASK_ADD, ERRAND_TASK_UPDATE, ERRAND_TASK_DELETE, ERRAND_QUIZ_LINK,
				ERRAND_QUIZ_SUBMIT, ERRAND_HABIT_COMPLETE, ERRAND_ARCHIVE, ERRAND_UNARCHIVE, ERRAND_REPORT_UPDATE,
				POOL_CREATE, POOL_UPDATE, POOL_DELETE, POOL_QUESTION_ADD, POOL_QUESTION_UPDATE, POOL_QUESTION_DELETE,
				MEDIA_FILE_PRUNE, MEDIA_CONTENT_PRUNE, MEDIA_ORPHAN_FILE_CLEANUP, SEED_RUN, SEED_DROP, SEED_CREATE,
				SEED_COPY, SEED_RENAME, SEED_MOVE, SEED_DELETE, SEED_ACTIVE, SEED_ADD, SEED_REMOVE);
	}

	private AuditAction() {
	}

}
