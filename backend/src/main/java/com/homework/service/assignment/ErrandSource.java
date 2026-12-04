package com.homework.service.assignment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Assignment;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.repository.AssignmentRepository;
import com.homework.service.product.ProductSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The errand read source: an errand is its <em>ticket</em> (the {@code assignment} row —
 * kind, assignee, QUIZ link, due and recurrence) + its shared {@code post} base row (id
 * space, media home, content-search home) — and this materializes the wire-shaped
 * {@link Errand} carriers the errand services and enrichers run on.
 *
 * <p>
 * Read-only; the write path keeps the ticket in step in the caller's transaction.
 */
@Component
public class ErrandSource {

	private static final Logger log = LoggerFactory.getLogger(ErrandSource.class);

	private final AssignmentRepository assignmentRepository;

	private final AssignmentIds assignmentIds;

	private final ProductSource productSource;

	private final ObjectMapper objectMapper;

	private final JdbcTemplate jdbcTemplate;

	public ErrandSource(AssignmentRepository assignmentRepository, AssignmentIds assignmentIds,
			ProductSource productSource, ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
		this.assignmentRepository = assignmentRepository;
		this.assignmentIds = assignmentIds;
		this.productSource = productSource;
		this.objectMapper = objectMapper;
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * The base ids of every errand ticket flagged in {@code specs.seed} (the seed drop's
	 * errand set — each ticket's own {@code references.base} id).
	 */
	public List<UUID> flaggedSeedErrandIds() {
		return flaggedSeedErrandIds(null);
	}

	/**
	 * The base ids of every errand ticket flagged in {@code specs.seed} (all seeders when
	 * {@code file} is null, else the one seeder whose {@code specs.seed.file} matches).
	 */
	public List<UUID> flaggedSeedErrandIds(String file) {
		boolean all = file == null;
		String sql = "SELECT DISTINCT a.references #>> '{base,0}' FROM assignment a WHERE a.specs -> 'seed' IS NOT NULL"
				+ (all ? "" : " AND a.specs -> 'seed' ->> 'file' = ?");
		List<String> rows;
		if (all) {
			rows = jdbcTemplate.queryForList(sql, String.class);
		}
		else {
			rows = jdbcTemplate.queryForList(sql, String.class, file);
		}
		return rows.stream().filter(s -> s != null && !s.isBlank()).map(UUID::fromString).toList();
	}

	/**
	 * Every errand (its ticket + base row), newest first.
	 */
	public List<Errand> all() {
		return materialize(assignmentRepository.findAllByOrderByCreatedDesc());
	}

	/**
	 * The given errands by base id (ids that are missing, or have no ticket, are dropped
	 * silently — the batched-read contract).
	 */
	public List<Errand> byIds(Collection<UUID> baseIds) {
		if (baseIds == null || baseIds.isEmpty()) {
			return List.of();
		}
		Set<UUID> tickets = new LinkedHashSet<>();
		for (UUID id : new LinkedHashSet<>(baseIds)) {
			if (id == null) {
				continue;
			}
			UUID ticket = assignmentIds.assignmentIdFor(id);
			if (ticket != null) {
				tickets.add(ticket);
			}
		}
		if (tickets.isEmpty()) {
			return List.of();
		}
		return materialize(assignmentRepository.findAllById(tickets));
	}

	/**
	 * One errand by its base id; {@code null} when no ticket (or base row) maps to it —
	 * the caller's 404.
	 */
	public Errand byId(UUID baseId) {
		List<Errand> found = byIds(List.of(baseId));
		return found.isEmpty() ? null : found.get(0);
	}

	/**
	 * Whether the given base row carries an errand ticket — the plain-post scoping guard
	 * (an errand base row must never surface through the post surface; a base row is an
	 * errand iff its ticket carries it).
	 */
	public boolean isErrandBase(UUID productId) {
		if (productId == null) {
			return false;
		}
		return assignmentIds.assignmentIdFor(productId) != null;
	}

	// ------------------------------------------------------------------
	// Materialization (ticket + base row → the wire-shaped carrier)
	// ------------------------------------------------------------------

	/**
	 * The ticket rows (only those with a base link and an errand kind) → {@link Errand}
	 * carriers: the ticket supplies the kind, assignee, QUIZ link, due and recurrence;
	 * the base row supplies the id, title, content, author, subject and timestamps.
	 */
	private List<Errand> materialize(List<Assignment> tickets) {
		if (tickets == null || tickets.isEmpty()) {
			return List.of();
		}
		Map<UUID, UUID> bases = assignmentIds.baseProductIds(tickets.stream().map(Assignment::getId).toList());
		List<UUID> baseIds = new ArrayList<>();
		for (Assignment a : tickets) {
			if (bases.get(a.getId()) == null) {
				continue;
			}
			baseIds.add(bases.get(a.getId()));
		}
		if (baseIds.isEmpty()) {
			return List.of();
		}
		Map<UUID, Post> baseRows = new HashMap<>();
		for (Post base : productSource.baseRowByIds(baseIds)) {
			baseRows.put(base.getId(), base);
		}
		List<Errand> out = new ArrayList<>();
		for (Assignment a : tickets) {
			UUID baseId = bases.get(a.getId());
			if (baseId == null) {
				continue;
			}
			// The quiz reference is the ticket's quiz link directly; toErrand nulls it
			// for non-QUIZ tickets.
			UUID ref = quizReference(a);
			Errand e = toErrand(a, baseRows.get(baseId), ref);
			if (e != null) {
				out.add(e);
			}
		}
		return out;
	}

	/**
	 * One ticket → carrier; {@code null} when the ticket is not an errand (a foreign
	 * kind) or its base row is absent.
	 */
	private Errand toErrand(Assignment a, Post base, UUID quizId) {
		if (base == null) {
			log.warn("Errand read: ticket {} has no base post row; not materializing it", a.getId());
			return null;
		}
		ErrandKind kind = kindOf(firstKind(a));
		if (kind == null) {
			return null;
		}
		JsonNode specs = parse(a.getSpecs());
		JsonNode recurrence = specs != null ? specs.path("recurrence") : null;
		String rule = recurrence != null ? recurrence.path("rrule").asText(null) : null;
		Errand e = new Errand();
		e.setId(base.getId());
		e.setTitle(base.getTitle());
		e.setContent(base.getContent());
		e.setAuthorId(base.getAuthorId());
		e.setSubjectId(base.getSubjectId());
		e.setCreatedAt(base.getCreatedAt());
		e.setUpdatedAt(base.getUpdatedAt());
		e.setKind(kind);
		e.setAssigneeId(a.getAssignee());
		e.setQuizId(kind == ErrandKind.QUIZ ? quizId : null);
		e.setQuizShuffle(kind == ErrandKind.QUIZ && specs != null && specs.path("shuffle").asBoolean(false));
		e.setDueAt(instantOrNull(specs != null ? specs.path("due").asText(null) : null));
		e.setIsRecurring(rule != null);
		e.setRecurrenceRule(rule);
		return e;
	}

	/**
	 * The ticket's governed kind → the errand kind (the inverse of the write path's
	 * mapping in {@link AssignmentWrites}); {@code null} for a non-errand ticket.
	 */
	private static ErrandKind kindOf(String governed) {
		return switch (governed == null ? "" : governed) {
			case "habit" -> ErrandKind.HABIT;
			case "quiz-take" -> ErrandKind.QUIZ;
			case "task-do" -> ErrandKind.SIMPLE;
			default -> null;
		};
	}

	/** The ticket's first {@code kinds} entry (or {@code null}). */
	private String firstKind(Assignment a) {
		JsonNode kinds = parse(a.getKinds());
		return (kinds != null && kinds.isArray() && kinds.size() > 0) ? kinds.get(0).asText() : null;
	}

	/**
	 * The ticket's linked quiz product (the {@code references.quiz} link, QUIZ tickets
	 * only); {@code null} when absent.
	 */
	private UUID quizReference(Assignment a) {
		JsonNode refs = parse(a.getReferences());
		if (refs == null) {
			return null;
		}
		JsonNode quiz = refs.get("quiz");
		if (quiz == null || !quiz.isArray() || quiz.size() == 0) {
			return null;
		}
		try {
			return UUID.fromString(quiz.get(0).asText());
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Parses a stored JSON column as a tree ({@code null}-safe; malformed → null). */
	private JsonNode parse(String raw) {
		if (raw == null) {
			return null;
		}
		try {
			return objectMapper.readTree(raw);
		}
		catch (JsonProcessingException e) {
			return null;
		}
	}

	/** An ISO-8601 instant from the specs (or {@code null}). */
	private static Instant instantOrNull(String iso) {
		if (iso == null || iso.isBlank()) {
			return null;
		}
		try {
			return Instant.parse(iso);
		}
		catch (RuntimeException e) {
			return null;
		}
	}

}
