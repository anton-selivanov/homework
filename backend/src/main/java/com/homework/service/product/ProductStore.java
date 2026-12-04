package com.homework.service.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.util.Json;
import com.homework.productkinds.QuizSpec;
import com.homework.productkinds.Specs;
import com.homework.productkinds.SubjectSpec;
import com.homework.productkinds.TaskSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The {@code product} row write path: the single owner of the product-row SQL. Every
 * upsert ({@code upsertRow}/{@code upsertQuizMembers}/{@code upsertSubjectRow}/
 * {@code upsertQuestionRow}/{@code upsertQuizRow}/{@code upsertTaskRow}) funnels through
 * one shared upsert pair ({@link #upsertBaseRow} / {@link #upsertLeafRow}), so the row
 * shape cannot drift; the write path and the seed both persist through it. Also owns the
 * per-kind reads ({@code quizMembers}) and the delete sweep ({@code removeRow}).
 *
 * <p>
 * The product rows are written directly by the write path at write time, and the read
 * side (see {@link ProductSource}) reads them back.
 *
 * <p>
 * Row mapping follows {@code docs/DATA_MODEL.md} §4.2: the same kinds,
 * {@code name}/{@code body}/{@code authors}/{@code subjects} columns and
 * registry-governed {@code specs}. One deliberate choice: a question's {@code options}
 * are stored as <em>raw JSON</em> (the array verbatim) rather than through the registry's
 * typed {@code QuestionItem} — the stored shape is polymorphic (scored {@code {text,
 * score}} items for CHOICE/TEXT/ORDER, {@code {left, right}} pairs for MATCH/SORT) and
 * the typed record would silently corrupt the pairs. The raw array is exactly what the
 * read path ({@code QuestionOptions.parse}/{@code parsePairs}) and the write-path
 * validator consume.
 */
@Component
public class ProductStore {

	private static final Logger log = LoggerFactory.getLogger(ProductStore.class);

	/** The single-kind names a product row can carry (the registry's kind ids). */
	private static final String SUBJECT = "subject";

	private static final String QUESTION = "question";

	private static final String QUIZ = "quiz";

	private static final String TASK = "task";

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	public ProductStore(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	/**
	 * The write path's single-row persistence: upserts one product row under the given
	 * product id — in the <em>caller's</em> transaction, so the write and its product row
	 * commit or roll back together. The spec is kind-validated by the caller (D22).
	 * @param id the row's product id (its content id — the two are the same UUID)
	 * @param specsJson the kind-validated, already-serialized {@code specs} document (the
	 * write path serializes the record it validated)
	 */
	public void upsertRow(UUID id, String kind, String name, String body, Long authorId, UUID subjectId,
			String specsJson, Instant created, Instant updated) {
		upsertBaseRow(new ProductRow(id, kind, name, body, authorsJson(authorId), subjectsJson(subjectId), null,
				specsJson, created, updated));
	}

	/**
	 * The content base-row upsert: the conflict-update refreshes {@code updated} and
	 * leaves {@code references} (the ProductMedia-owned media section) alone.
	 */
	private void upsertBaseRow(ProductRow r) {
		write(r, "kinds = EXCLUDED.kinds, name = EXCLUDED.name, body = EXCLUDED.body, authors = EXCLUDED.authors,"
				+ " subjects = EXCLUDED.subjects, specs = EXCLUDED.specs, updated = EXCLUDED.updated");
	}

	/**
	 * The leaf-row upsert (subject/quiz/question/task): the conflict-update writes
	 * {@code references} and leaves {@code updated}, matching the prior per-method SQL.
	 */
	private void upsertLeafRow(ProductRow r) {
		write(r, "kinds = EXCLUDED.kinds, name = EXCLUDED.name, body = EXCLUDED.body, authors = EXCLUDED.authors,"
				+ " subjects = EXCLUDED.subjects, \"references\" = EXCLUDED.\"references\", specs = EXCLUDED.specs");
	}

	/**
	 * The single definition of the {@code INSERT ... ON CONFLICT (id) DO UPDATE SET ...}
	 * SQL both upsert families funnel through, so the row shape cannot drift;
	 * {@code updateSet} is the only thing that differs between the two.
	 */
	private void write(ProductRow r, String updateSet) {
		jdbcTemplate.update(
				"INSERT INTO product (id, kinds, name, body, authors, subjects, \"references\", specs, created,"
						+ " updated) VALUES (?, ?::jsonb, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::timestamptz,"
						+ " ?::timestamptz) ON CONFLICT (id) DO UPDATE SET " + updateSet,
				r.id(), Json.kindJson(objectMapper, r.kind()), r.name(), r.body(), r.authorsJson(), r.subjectsJson(),
				r.referencesJson(), r.specsJson(), timestamp(r.created()), timestamp(r.updated()));
	}

	/**
	 * Whether the given product id already carries a product row — the media path's "the
	 * stable product id exists" check, which must not re-kind or re-spec a row the write
	 * path already owns (e.g. an occasion row).
	 */
	public boolean rowExists(UUID id) {
		return !jdbcTemplate.query("SELECT 1 FROM product WHERE id = ?", (rs, n) -> 1L, id).isEmpty();
	}

	/**
	 * The write path's delete: removes the product row for the given product id — a no-op
	 * when the row was never written.
	 */
	public void removeRow(UUID id) {
		jdbcTemplate.update("DELETE FROM product WHERE id = ?", id);
	}

	/**
	 * The ids of every product row flagged in {@code specs.seed}, keyed by the row's
	 * first kind (the seed drop's match set — the drop removes exactly these rows).
	 */
	public Map<String, List<UUID>> flaggedSeedProductIds() {
		return flaggedSeedProductIds(null);
	}

	/**
	 * The ids of every product row flagged in {@code specs.seed} — all seeders when
	 * {@code file} is null, else the one seeder whose {@code specs.seed.file} matches —
	 * keyed by the row's first kind.
	 */
	public Map<String, List<UUID>> flaggedSeedProductIds(String file) {
		boolean all = file == null;
		String sql = "SELECT p.id, p.kinds->>0 AS kind FROM product p WHERE p.specs -> 'seed' IS NOT NULL"
				+ (all ? "" : " AND p.specs -> 'seed' ->> 'file' = ?");
		List<Object[]> rows;
		if (all) {
			rows = jdbcTemplate.query(sql, (rs, n) -> new Object[] { rs.getObject(1, UUID.class), rs.getString(2) });
		}
		else {
			rows = jdbcTemplate.query(sql, (rs, n) -> new Object[] { rs.getObject(1, UUID.class), rs.getString(2) },
					file);
		}
		Map<String, List<UUID>> byKind = new LinkedHashMap<>();
		for (Object[] row : rows) {
			String kind = (String) row[1];
			byKind.computeIfAbsent(kind == null ? "" : kind, k -> new ArrayList<>()).add((UUID) row[0]);
		}
		return byKind;
	}

	/**
	 * Whether the given product row is an occasion (its {@code kinds} carry
	 * {@code "occasion"}) — the seed drop's post/occasion surface split.
	 */
	public boolean isOccasion(UUID id) {
		return !jdbcTemplate
			.query("SELECT 1 FROM product p WHERE p.id = ? AND p.kinds @> ?::jsonb", (rs, n) -> 1L, id,
					"[\"occasion\"]")
			.isEmpty();
	}

	/**
	 * The quiz domain's delete (write path + seed): removes the quiz's question product
	 * rows (its current members, read from the quiz product) and the quiz product row. A
	 * no-op for a quiz that was never written.
	 */
	public void removeQuizProduct(UUID quizId) {
		for (UUID questionProductId : quizMembers(quizId)) {
			jdbcTemplate.update("DELETE FROM product WHERE id = ?", questionProductId);
		}
		removeRow(quizId);
	}

	/**
	 * The quiz's current member question product ids, in member order (empty when the
	 * quiz product is absent or carries no members).
	 */
	public List<UUID> quizMembers(UUID quizId) {
		List<String> rows = jdbcTemplate.query("SELECT \"references\" FROM product WHERE id = ?",
				(rs, n) -> rs.getString(1), quizId);
		if (rows.isEmpty() || rows.get(0) == null) {
			return List.of();
		}
		return parseMembers(rows.get(0));
	}

	/**
	 * Re-stamps the quiz product's member list — the write path's question create/delete
	 * half: the quiz row keeps its own name/subject/specs, only the
	 * {@code references.members} change. A no-op when the quiz product is absent (a
	 * question out of its bank).
	 */
	public void upsertQuizMembers(UUID quizId, List<UUID> memberProductIds) {
		List<String[]> row = jdbcTemplate.query("SELECT name, subjects FROM product WHERE id = ?",
				(rs, n) -> new String[] { rs.getString(1), rs.getString(2) }, quizId);
		if (row.isEmpty()) {
			log.warn("Product store: quiz product {} is gone; its members are not re-stamped", quizId);
			return;
		}
		String subjectsJson = row.get(0)[1] == null ? emptyListJson() : row.get(0)[1];
		// Keep the row's existing name/subjects verbatim; only references.members (and
		// the
		// quiz spec) change.
		upsertLeafRow(new ProductRow(quizId, QUIZ, row.get(0)[0], null, emptyListJson(), subjectsJson,
				membersJson(memberProductIds), Specs.write(objectMapper, QuizSpec.defaults()), Instant.now(),
				Instant.now()));
	}

	/**
	 * The shared {@code ["subject"]} upsert: upserts one product row under the given
	 * subject id — in the caller's transaction, so the seed and the write path commit
	 * their rows in the caller's unit. The row's name/description are the columns,
	 * color/order/parent the registry-governed specs; a subject files no
	 * authors/subjects/links.
	 */
	public void upsertSubjectRow(SubjectUpsert s) {
		upsertLeafRow(new ProductRow(s.id(), SUBJECT, s.name(), s.description(), emptyListJson(), emptyListJson(), null,
				Specs.write(objectMapper, new SubjectSpec(s.color(), s.orderNumber(), s.parent())), Instant.now(),
				Instant.now()));
	}

	/**
	 * The id of the subject whose name is {@code name} (null when absent) — the seed's
	 * name→id resolution (in the caller's transaction, so a subject created earlier in
	 * the same seed run resolves; the committed-read surface is
	 * {@code ProductSource.subjectsNamed}).
	 */
	public UUID subjectIdByName(String name) {
		List<UUID> productIds = jdbcTemplate.query("SELECT id FROM product WHERE kinds @> ?::jsonb AND name = ?",
				(rs, n) -> rs.getObject("id", UUID.class), Json.kindJson(objectMapper, SUBJECT), name);
		return productIds.isEmpty() ? null : productIds.get(0);
	}

	/**
	 * Whether a {@code ["subject"]} product with the given name already exists (the
	 * seed's idempotency guard — a committed read, so a subject created in a prior seed
	 * run is seen and skipped).
	 */
	public boolean subjectExists(String name) {
		return !jdbcTemplate
			.query("SELECT 1 FROM product WHERE kinds @> ?::jsonb AND name = ?", (rs, n) -> 1L,
					Json.kindJson(objectMapper, SUBJECT), name)
			.isEmpty();
	}

	/**
	 * One question row → one {@code ["question"]} product (upserted — the prompt is the
	 * body, the options stay raw JSON — see the class note), returning the stable product
	 * id (the caller appends it as a member of the quiz). Shared by the write path and
	 * the seed, so the row shape cannot drift.
	 */
	public UUID upsertQuestionRow(QuestionUpsert q) {
		upsertLeafRow(new ProductRow(q.id(), QUESTION, null, q.prompt(), emptyListJson(), emptyListJson(), null,
				questionSpecs(q), Instant.now(), Instant.now()));
		return q.id();
	}

	/**
	 * One quiz row → one {@code ["quiz"]} product (upserted); the given member question
	 * product ids become its {@code references.members} (1-based order). Shared by the
	 * write path and the seed, so the row shape cannot drift.
	 */
	public void upsertQuizRow(QuizUpsert q, List<UUID> memberProductIds) {
		upsertLeafRow(new ProductRow(q.id(), QUIZ, q.title(), null, emptyListJson(), subjectsJson(q.subjectId()),
				membersJson(memberProductIds), Specs.write(objectMapper, QuizSpec.defaults()), Instant.now(),
				Instant.now()));
	}

	/**
	 * The shared task write-path upsert: upserts one {@code ["task"]} product under the
	 * given task id — in the <em>caller's</em> transaction, so the write path persists
	 * the row in the same transaction as the owning errand's write. The task's text is
	 * the {@code name}; {@code weight} + {@code order} the registry-governed
	 * {@code specs}; the author / subject the owning errand's post base; the base itself
	 * the {@code references} link (product→product).
	 */
	public void upsertTaskRow(TaskUpsert row) {
		upsertLeafRow(new ProductRow(row.id(), TASK, row.text(), null, authorsJson(row.authorId()),
				subjectsJson(row.subjectId()), taskReferencesJson(row),
				Specs.write(objectMapper, new TaskSpec(row.weight(), row.orderNumber())), Instant.now(),
				Instant.now()));
	}

	// ------------------------------------------------------------------
	// JSON section builders
	// ------------------------------------------------------------------

	/** The empty JSON list — the NOT NULL list columns for rows without a value. */
	private String emptyListJson() {
		return Json.serialize(objectMapper, List.of());
	}

	/** {@code [author_id]} when the row has an author; {@code []} otherwise. */
	private String authorsJson(Long authorId) {
		return authorId == null ? emptyListJson() : Json.serialize(objectMapper, List.of(authorId));
	}

	/**
	 * The {@code subject_id} as its product id (they are the same UUID); {@code []} when
	 * the row has none.
	 */
	private String subjectsJson(UUID subjectId) {
		if (subjectId == null) {
			return emptyListJson();
		}
		return Json.serialize(objectMapper, List.of(subjectId));
	}

	/**
	 * The quiz's questions as {@code {members: [{id, order}]}} — 1-based positions in the
	 * given order (the write path's create appends, the delete drops).
	 */
	private String membersJson(List<UUID> questionProductIds) {
		List<Map<String, Object>> members = new ArrayList<>();
		int order = 1;
		for (UUID productId : questionProductIds) {
			Map<String, Object> member = new LinkedHashMap<>();
			member.put("id", productId.toString());
			member.put("order", order++);
			members.add(member);
		}
		return Json.serialize(objectMapper, Map.of("members", members));
	}

	/**
	 * Parses a quiz product's {@code references} ({@code {members: [{id, order}]}}) into
	 * the member product ids ordered by their {@code order} (unparsable members are
	 * skipped — tolerant read, D22).
	 */
	private List<UUID> parseMembers(String referencesJson) {
		JsonNode references = null;
		if (referencesJson != null && !referencesJson.isBlank()) {
			try {
				references = Json.tree(objectMapper, referencesJson);
			}
			catch (RuntimeException e) {
				return List.of();
			}
		}
		if (references == null) {
			return List.of();
		}
		JsonNode members = references.path("members");
		if (!members.isArray()) {
			return List.of();
		}
		List<Map.Entry<Integer, UUID>> ordered = new ArrayList<>();
		int position = 0;
		for (JsonNode member : members) {
			String id = member.path("id").asText(null);
			if (id == null) {
				continue;
			}
			try {
				ordered.add(Map.entry(member.path("order").asInt(position), UUID.fromString(id)));
			}
			catch (IllegalArgumentException ignored) {
				// An unparsable member id is skipped (tolerant read).
			}
			position++;
		}
		ordered.sort(Comparator.comparingInt(Map.Entry::getKey));
		List<UUID> out = new ArrayList<>(ordered.size());
		for (Map.Entry<Integer, UUID> e : ordered) {
			out.add(e.getValue());
		}
		return out;
	}

	/**
	 * The task's owning errand post base as its single {@code references} link (the base
	 * row's own product id); {@code []} when there is no base.
	 */
	private String taskReferencesJson(TaskUpsert t) {
		if (t.errandId() == null) {
			return emptyListJson();
		}
		return Json.serialize(objectMapper, List.of(t.errandId()));
	}

	/**
	 * The question's {@code specs} document: {@code type} / {@code scorer} from the row,
	 * {@code options} the array verbatim (raw JSON — see the class note).
	 */
	private String questionSpecs(QuestionUpsert q) {
		ObjectNode spec = objectMapper.createObjectNode();
		spec.put("type", q.type());
		JsonNode options = (q.options() == null || q.options().isBlank()) ? objectMapper.createArrayNode()
				: Json.tree(objectMapper, q.options());
		spec.set("options", options);
		spec.put("scorer", q.scorer());
		return spec.toString();
	}
	// ------------------------------------------------------------------
	// Upsert payloads
	// ------------------------------------------------------------------

	/**
	 * One product-row upsert payload (the single shape both upsert families write —
	 * {@link #upsertBaseRow} or {@link #upsertLeafRow}). {@code authorsJson} /
	 * {@code subjectsJson} / {@code referencesJson} are the raw JSONB column values (an
	 * empty list, an id list, a members doc, or a verbatim read-back).
	 */
	public record ProductRow(UUID id, String kind, String name, String body, String authorsJson, String subjectsJson,
			String referencesJson, String specsJson, Instant created, Instant updated) {

	}

	/** A subject row's upsert payload (the write path and the seed both use it). */
	public record SubjectUpsert(UUID id, String name, String description, Integer orderNumber, String color,
			boolean parent) {

	}

	/** A question row's upsert payload. */
	public record QuestionUpsert(UUID id, UUID quizId, String prompt, String type, String options, String scorer) {

	}

	/** A quiz row's upsert payload. */
	public record QuizUpsert(UUID id, String title, UUID subjectId) {

	}

	/**
	 * A task row's upsert payload (with its owning errand's post base author / subject).
	 */
	public record TaskUpsert(UUID id, UUID errandId, Integer orderNumber, String text, Integer weight, Long authorId,
			UUID subjectId) {

	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	/** Binds an {@code Instant} as a driver-compatible {@code Timestamp} (null-safe). */
	private static Timestamp timestamp(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

}
