package com.homework.dto.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Product;
import com.homework.util.Json;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read response for one {@code product} row (table 2 of the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.2).
 *
 * <p>
 * The JSONB sections arrive as the shapes the client consumes: {@code kinds} and
 * {@code authors} as id lists, {@code subjects} as product-id lists, and
 * {@code references}/{@code specs} as raw JSON objects (the per-kind flesh stays raw here
 * — kind-typed validation is the registry's job on the write path, step 2.5).
 * {@code name}/{@code body} are null when the row has none; the raw-JSON sections are
 * null when the row stores none (or stores something malformed — see
 * {@link #from(Product, ObjectMapper)}).
 *
 * <p>
 * {@code legacyId} (a wire-contract field the frontend navigates and deletes by) is the
 * row's own id — the product UUID <em>is</em> the content id.
 *
 * <p>
 * {@code authorName} is the first author's display name, resolved by the caller against
 * the account tables (viewer-aware, the same rule as the post author name). Null when the
 * row has no author or the account no longer exists — the {@code authors} ids are always
 * preserved.
 */
public record ProductResponse(UUID id, List<String> kinds, String name, String body, List<Long> authors,
		String authorName, List<UUID> subjects, JsonNode references, JsonNode specs, UUID legacyId, Instant created,
		Instant updated) {

	/**
	 * Maps one stored row to its response (base id and author name left null — the caller
	 * resolves them when they are known; see
	 * {@link #from(Product, ObjectMapper, Long, String)}).
	 *
	 * <p>
	 * Reads are deliberately tolerant: a missing or malformed JSONB section maps to
	 * {@code null} instead of failing the whole list — layered integrity (D22) puts the
	 * type-safety net on the write path (the product-kinds registry validators) and on
	 * the test seed, so a stray row can never take the product list down with it.
	 */
	public static ProductResponse from(Product p, ObjectMapper mapper) {
		return from(p, mapper, null, null);
	}

	/**
	 * Maps one stored row to its response, stamping its base id (the wire-contract
	 * {@code legacyId}; the row's own id today) and its first author's display name (null
	 * when the caller has none — an account that no longer exists).
	 */
	public static ProductResponse from(Product p, ObjectMapper mapper, UUID legacyId, String authorName) {
		return new ProductResponse(p.getId(), Json.textList(mapper, p.getKinds()), p.getName(), p.getBody(),
				Json.longList(mapper, p.getAuthors()), authorName, Json.uuidList(mapper, p.getSubjects()),
				Json.object(mapper, p.getReferences()), Json.object(mapper, p.getSpecs()), legacyId, p.getCreated(),
				p.getUpdated());
	}

}
