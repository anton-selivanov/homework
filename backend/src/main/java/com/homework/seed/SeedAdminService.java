package com.homework.seed;

import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import org.springframework.stereotype.Service;

/**
 * The admin's seeder file operations — create / copy / rename / delete. The file
 * mechanics stay in {@link SeedPackagesStore} (pure I/O); this service is the single
 * place that pairs a file change with its audit record — the app-wide rule that auditing
 * happens in the service layer, never in the controller. Each method runs the store
 * operation first and then records the audit event (the same "audit in the caller's
 * transaction" semantics every other domain uses; a failed file op never audits).
 */
@Service
public class SeedAdminService {

	private final SeedPackagesStore store;

	private final AuditService auditService;

	public SeedAdminService(SeedPackagesStore store, AuditService auditService) {
		this.store = store;
		this.auditService = auditService;
	}

	/**
	 * Creates a fresh empty seeder (a flat file, no data sections) with a generated safe
	 * id and a default visible name — the admin's "New seeder" button (private by
	 * default).
	 */
	public SeedPackage create(String name, String description) {
		return create(name, description, SeedPackagesStore.SCOPE_PRIVATE);
	}

	/**
	 * Creates a fresh empty seeder in the requested scope (public / private; blank →
	 * private) with a generated safe id and a default visible name.
	 */
	public SeedPackage create(String name, String description, String scope) {
		SeedPackage created = store.createNew(name, description, scope);
		auditService.log(AuditAction.SEED_CREATE,
				"Created seeder '" + created.id() + "' (name='" + created.name() + "', scope="
						+ (SeedPackagesStore.SCOPE_PUBLIC.equals(store.scope(created.id())) ? "public" : "private")
						+ ")");
		return created;
	}

	/** Duplicates a seeder as a new one (fresh id, name {@code "<name> copy"}). */
	public SeedPackage copy(String id) {
		SeedPackage copied = store.copy(id);
		auditService.log(AuditAction.SEED_COPY, "Copied seeder '" + id + "' to '" + copied.id() + "'");
		return copied;
	}

	/** Renames a seeder's visible name (its id / seeded rows are unchanged). */
	public SeedPackage rename(String id, String newName) {
		SeedPackage renamed = store.rename(id, newName);
		auditService.log(AuditAction.SEED_RENAME, "Renamed seeder '" + id + "' to '" + renamed.name() + "'");
		return renamed;
	}

	/**
	 * Deletes a seeder (a flat file, or a packaged directory together with its media).
	 */
	public void delete(String id) {
		store.delete(id);
		auditService.log(AuditAction.SEED_DELETE, "Deleted seeder '" + id + "'");
	}

	/**
	 * Moves a seeder between its two scopes (public ↔ private). The seeder id and its
	 * seeded rows are unaffected — only the folder (and thus its git visibility) changes.
	 */
	public SeedPackage move(String id, String scope) {
		String target = "public".equalsIgnoreCase(scope) ? "public" : "private";
		SeedPackage moved = store.move(id, scope);
		auditService.log(AuditAction.SEED_MOVE, "Moved seeder '" + id + "' to the " + target + " folder");
		return moved;
	}

}
