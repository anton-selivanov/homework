package com.homework.service.audit;

import com.homework.dto.audit.AuditLogResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.entity.Record;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.repository.PersonRepository;
import com.homework.repository.RecordRepository;
import com.homework.security.CurrentUser;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.record.AuditRecordWriter;
import com.homework.util.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service dedicated to the system audit trail: recording events ({@link #log}) and,
 * read-only, listing them for the admin log view ({@link #list}).
 *
 * <p>
 * <b>Transaction semantics:</b> {@link #log} participates in the caller's transaction (it
 * opens none of its own) — a failed audit write rolls back the business operation with
 * it, and a rolled-back business operation drops its audit entry. Deliberate: a
 * consistent trail matters more than audit durability on failure at this scale.
 *
 * <p>
 * The append-only {@code record} row is the audit trail: {@link #log} writes it at write
 * time (the {@link AuditRecordWriter}), and {@link #list} reads it back — the audited
 * action as the event, the linked user as the typed {@code actor} edge, and the entry's
 * timestamp as {@code occurred} — so the read and the write share one shape.
 *
 * <p>
 * The full list of audited actions lives in {@link AuditAction} (the single code-level
 * source of truth); {@code backend/ARCHITECTURE.md} ("Audit Logging") documents the
 * transaction semantics and which endpoints are audited. Read endpoints are not audited.
 */
@Service
public class AuditService {

	private final AuditRecordWriter auditRecordWriter;

	private final RecordRepository recordRepository;

	private final PersonRepository personRepository;

	private final PersonUserMapper personUserMapper;

	public AuditService(AuditRecordWriter auditRecordWriter, RecordRepository recordRepository,
			PersonRepository personRepository, PersonUserMapper personUserMapper) {
		this.auditRecordWriter = auditRecordWriter;
		this.recordRepository = recordRepository;
		this.personRepository = personRepository;
		this.personUserMapper = personUserMapper;
	}

	/**
	 * Records an audit event for the currently authenticated user, resolving the actor
	 * from the request context. Write services that capture {@code CurrentUser.current()}
	 * solely to pass it to audit can call this instead.
	 * @param action a short event name (e.g. {@code LOGIN_SUCCESS})
	 * @param details human-readable context
	 */
	public void log(String action, String details) {
		log(CurrentUser.currentOrNull(), action, details);
	}

	/**
	 * Records an audit event for a specific user.
	 * @param user the user the event relates to, or {@code null} when the event has no
	 * linked user (e.g. a failed login for a non-existent user)
	 * @param action a short event name (e.g. {@code LOGIN_SUCCESS})
	 * @param details human-readable context
	 */
	public void log(User user, String action, String details) {
		auditRecordWriter.recordAudit(action, user != null ? user.getId() : null, details);
	}

	/**
	 * Lists audit entries newest-first (occurred, then id, descending) for the admin log
	 * view, windowed into the requested page.
	 *
	 * <p>
	 * All filters are optional and combine with AND:
	 * <ul>
	 * <li>{@code action} — exact match on the audited action (the record's event);</li>
	 * <li>{@code username} — case-insensitive substring of the actor's username (events
	 * with no linked user never match);</li>
	 * <li>{@code from} / {@code to} — inclusive local-day window on the entry's
	 * timestamp, {@code yyyy-MM-dd}, bounded at the server's local zone (UTC in
	 * production).</li>
	 * </ul>
	 * Read-only: the trail is append-only and this method never writes.
	 * @throws BadRequestException when a date filter is not a {@code yyyy-MM-dd} date
	 */
	@Transactional(readOnly = true)
	public PagedResponse<AuditLogResponse> list(int page, int size, String action, String username, String from,
			String to) {
		LocalDate fromDay = parseDay(from, "from");
		LocalDate toDay = parseDay(to, "to");
		Instant fromInstant = fromDay == null ? null : dayStart(fromDay);
		Instant toInstant = toDay == null ? null : dayStart(toDay.plusDays(1));

		String resolvedAction = (action == null) ? null : action.trim();
		List<Record> rows = recordRepository.findAllByOrderByOccurredDesc()
			.stream()
			.filter(r -> resolvedAction == null || resolvedAction.equals(r.getEvent()))
			.filter(r -> fromInstant == null || !r.getOccurred().isBefore(fromInstant))
			.filter(r -> toInstant == null || r.getOccurred().isBefore(toInstant))
			.sorted(Comparator.comparing(Record::getOccurred, Comparator.reverseOrder())
				.thenComparing(Record::getId, Comparator.reverseOrder()))
			.toList();

		// The actor display identity (the username filter + the response's username/role)
		// is resolved from the typed actor edge via the person row — an event with no
		// actor (or an orphaned one) never matches a username filter.
		Map<Long, User> actors = actorsFor(rows);
		if (username != null && !username.isBlank()) {
			String needle = username.trim().toLowerCase(Locale.ROOT);
			rows = rows.stream().filter(r -> matchesUsername(actors, r, needle)).toList();
		}

		List<AuditLogResponse> items = rows.stream()
			.map(r -> AuditLogResponse.from(r, r.getActor() == null ? null : actors.get(r.getActor())))
			.toList();
		return Paging.page(items, page, size);
	}

	/**
	 * The account shapes for the actors the given records name (orphaned ids omitted).
	 */
	private Map<Long, User> actorsFor(List<Record> rows) {
		List<Long> ids = rows.stream().map(Record::getActor).filter(Objects::nonNull).distinct().toList();
		if (ids.isEmpty()) {
			return Map.of();
		}
		return personRepository.findAllById(ids)
			.stream()
			.map(personUserMapper::toUser)
			.filter(Objects::nonNull)
			.collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
	}

	/**
	 * The username filter: the event's actor resolves to an account whose username
	 * contains the (already lower-cased) substring.
	 */
	private static boolean matchesUsername(Map<Long, User> actors, Record record, String needle) {
		if (record.getActor() == null) {
			return false;
		}
		User actor = actors.get(record.getActor());
		return actor != null && actor.getUsername() != null
				&& actor.getUsername().toLowerCase(Locale.ROOT).contains(needle);
	}

	/** A {@code yyyy-MM-dd} filter bound, or {@code null} when the bound is absent. */
	private static LocalDate parseDay(String value, String param) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(value.trim());
		}
		catch (DateTimeParseException e) {
			throw new BadRequestException("Invalid " + param + " date (expected yyyy-MM-dd): " + value);
		}
	}

	/**
	 * The instant at the start of a local day (the server's zone — UTC in production).
	 */
	private static Instant dayStart(LocalDate day) {
		return day.atStartOfDay(ZoneId.systemDefault()).toInstant();
	}

}
