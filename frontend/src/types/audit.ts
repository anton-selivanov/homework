// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.

/**
 * One audit-trail entry (backend: `dto/audit.AuditLogResponse`, the append-only
 * `record` row). The trail is append-only; `username` and `role` are `null` when the
 * event has no linked user (e.g. a failed login for an unknown user).
 */
export interface AuditLogEntry {
  /** The record's id (UUID — used as the list's key). */
  id: string;
  /** The acting user's username (null when the event has no linked user). */
  username: string | null;
  /** The acting user's role (ADMIN/EDITOR/READER; null when the event has no linked user). */
  role: string | null;
  /** The audited action name (e.g. POST_CREATE). */
  action: string;
  /** Human-readable context (empty when the event recorded none). */
  details: string | null;
  /** When the event was recorded (ISO-8601). */
  timestamp: string;
}
