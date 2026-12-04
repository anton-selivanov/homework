package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.paging.PagedResponse;
import com.homework.dto.product.ProductResponse;
import com.homework.entity.Product;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import com.homework.security.SubjectAccess;
import com.homework.service.account.UserLookup;
import com.homework.service.awareness.comments.CommentReads;
import com.homework.util.Json;
import com.homework.util.Paging;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.productkinds.ProductTypeRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Read API for {@code product} rows: a kinds-filtered list and a get-by-id over the
 * 5-table model's creation table (see {@code docs/DATA_MODEL.md} §4.2).
 *
 * <p>
 * Each row's {@code legacyId} is stamped with its own id — the product UUID <em>is</em>
 * the content id, and the frontend navigates and deletes by that same UUID.
 *
 * <p>
 * Validation (layered integrity, D22): a {@code kind} filter is checked against the
 * registry's {@link ProductTypeRegistry} — an unknown kind is a 400, not a silently-empty
 * list.
 *
 * <p>
 * Parent/kid subject visibility: the list applies the same rule the content lists do (a
 * row without a subject passes; a row with a subject passes only when that subject is not
 * a parent subject), and the by-id read asserts it (a hidden subject is a 403).
 */
@Service
public class ProductService {

	private final ProductRepository productRepository;

	private final UserLookup userLookup;

	private final SubjectAccess subjectAccess;

	private final ObjectMapper objectMapper;

	/** The plain-post scoping guard (the post feed's errand-base exclusion). */
	private final ProductSource productSource;

	/**
	 * The shared comment-thread read core (the comment section's parent→comments read).
	 */
	private final CommentReads commentReads;

	public ProductService(ProductRepository productRepository, UserLookup userLookup, SubjectAccess subjectAccess,
			ObjectMapper objectMapper, ProductSource productSource, CommentReads commentReads) {
		this.productRepository = productRepository;
		this.userLookup = userLookup;
		this.subjectAccess = subjectAccess;
		this.objectMapper = objectMapper;
		this.productSource = productSource;
		this.commentReads = commentReads;
	}

	/**
	 * Products, newest first, windowed into the requested page (in-memory paging per the
	 * app's list pipelines, see {@link Paging}). Resolves the first author's display name
	 * in one batched account lookup.
	 * @param kind an optional kind id (e.g. {@code "post"}) — only products whose
	 * {@code kinds} list contains it are returned; blank/null means all
	 * @param subjectId an optional subject id — only products filed under that subject
	 * are returned (served by the {@code perf_product_by_subject} containment query).
	 * Needs a kind filter (the containment query is per kind); without one it is a 400.
	 * @param plain the plain-post scope (the post feed's read): when true, rows that are
	 * an errand's post base (an {@code assignment}'s {@code references.base}) are
	 * excluded — errands must not surface as posts. Default false keeps the raw read the
	 * errand pages use to look up their bases.
	 * @throws BadRequestException if the given kind is not registered in the
	 * product-kinds registry, or a subject filter is given without a kind filter (400).
	 */
	@Transactional(readOnly = true)
	public PagedResponse<ProductResponse> list(String kind, UUID subjectId, int page, int size, boolean plain) {
		String resolved = resolveKind(kind);
		if (subjectId != null && resolved == null) {
			throw new BadRequestException("A subject filter needs a kind filter");
		}
		List<Product> rows = subjectVisibility(rowsFor(resolved, subjectId));
		if (plain) {
			Set<UUID> bases = productSource.errandBaseIds(rows.stream().map(Product::getId).toList());
			rows = rows.stream().filter(p -> !bases.contains(p.getId())).toList();
		}
		List<ProductResponse> mapped = rows.stream()
			.map(p -> ProductResponse.from(p, objectMapper, p.getId(), null))
			.toList();
		return Paging.page(withAuthorNames(mapped), page, size);
	}

	/**
	 * One product by id (author name resolved).
	 * @throws ResourceNotFoundException if no product has this id (404).
	 */
	@Transactional(readOnly = true)
	public ProductResponse get(UUID id) {
		Product p = productRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
		assertSubjectVisible(p);
		return withAuthorNames(List.of(ProductResponse.from(p, objectMapper, id, null))).get(0);
	}

	/**
	 * One product by its content id and kind — the detail/edit pages' fetch. The id is
	 * the product UUID itself, and the read follows the by-id contract: a row whose kinds
	 * lack the requested kind is a 404, a hidden subject is a 403.
	 * @param kind the kind the row is (a 400 when unregistered). A row whose kinds lack
	 * it is a 404.
	 * @param id the product / content id.
	 * @throws BadRequestException if the kind is not registered in the product-kinds
	 * registry (400).
	 * @throws ResourceNotFoundException when no product has this id, or the row lacks the
	 * requested kind (404).
	 */
	@Transactional(readOnly = true)
	public ProductResponse getByKindAndId(String kind, UUID id) {
		String resolved = resolveKind(kind);
		Product p = productRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
		if (!containsKind(p, resolved)) {
			throw new ResourceNotFoundException(id + " is not a " + resolved + " row");
		}
		assertSubjectVisible(p);
		return withAuthorNames(List.of(ProductResponse.from(p, objectMapper, id, null))).get(0);
	}

	/**
	 * The comments attached to a parent entity — the comment section's read. Reads the
	 * maintained {@link CommentIndex} for the top-level comments (the posts whose leading
	 * {@code [Re](...)} link points at {@code (parentKind, parentId)}) plus their nested
	 * replies (links pointing at another comment) — oldest first, fetched as exactly
	 * those rows (no full-table scan). Every row passes the same parent/kid
	 * subject-visibility rule as the list (a hidden parent's comment stays hidden).
	 * @param parentKind the parent entity's kind (case-insensitive): {@code post},
	 * {@code errand} or {@code occasion}.
	 * @param parentId the parent entity's id. A {@code null} parent has no comments — the
	 * read degrades to an empty page without reading any rows.
	 * @throws BadRequestException if {@code parentKind} is missing or not one of
	 * {@code post} / {@code errand} / {@code occasion} (400).
	 */
	@Transactional(readOnly = true)
	public PagedResponse<ProductResponse> listComments(String parentKind, UUID parentId, int page, int size) {
		Kind parent = resolveParentKind(parentKind);
		if (parentId == null) {
			return Paging.page(List.of(), page, size);
		}
		// The shared comment-thread core (the reply-graph expansion, the one batched
		// fetch, and the oldest-first order); this surface keeps the parent/kid
		// subject-visibility rule and the raw-row mapping.
		List<Product> comments = subjectVisibility(commentReads.commentsFor(parent, parentId));
		List<ProductResponse> mapped = comments.stream()
			.map(p -> ProductResponse.from(p, objectMapper, p.getId(), null))
			.toList();
		return Paging.page(withAuthorNames(mapped), page, size);
	}

	/** The comment parent's kind — case-insensitive; anything else is a 400 (D22). */
	private static Kind resolveParentKind(String parentKind) {
		if (parentKind == null || parentKind.isBlank()) {
			throw new BadRequestException("A comment filter needs a parentKind");
		}
		String id = parentKind.trim().toLowerCase();
		return switch (id) {
			case "post" -> Kind.POST;
			case "errand" -> Kind.ERRAND;
			case "occasion" -> Kind.OCCASION;
			default -> throw new BadRequestException("Unknown comment parentKind: " + id);
		};
	}

	/**
	 * The list's parent/kid subject visibility — the same rule the content lists apply: a
	 * row without a subject always passes; a row with a subject passes when that subject
	 * is not a parent subject (or the viewer has full subject access). Unrestricted
	 * viewers keep every row — no extra lookups.
	 */
	private List<Product> subjectVisibility(List<Product> rows) {
		Set<UUID> visible = subjectAccess.visibleSubjectIds();
		if (visible == null) {
			return rows;
		}
		Set<UUID> subjectIds = new LinkedHashSet<>();
		for (Product row : rows) {
			subjectIds.addAll(parseSubjects(row.getSubjects()));
		}
		if (subjectIds.isEmpty()) {
			return rows;
		}
		return rows.stream().filter(row -> {
			List<UUID> subjects = parseSubjects(row.getSubjects());
			if (subjects.isEmpty()) {
				return true;
			}
			// The subject product id IS the id in the visibility set (they are the same
			// id).
			return subjects.stream().anyMatch(visible::contains);
		}).toList();
	}

	/**
	 * The by-id read's subject visibility: a restricted viewer touching a row filed under
	 * a parent subject is a 403. A subject-less row is never restricted.
	 */
	private void assertSubjectVisible(Product p) {
		List<UUID> subjects = parseSubjects(p.getSubjects());
		if (subjects.isEmpty()) {
			return;
		}
		subjectAccess.assertSubjectVisible(subjects.get(0));
	}

	/**
	 * The row's subject product ids, tolerant of a missing or malformed section (D22).
	 */
	private List<UUID> parseSubjects(String json) {
		List<UUID> subjects = Json.uuidList(objectMapper, json);
		return subjects == null ? List.of() : subjects;
	}

	/** The rows for the filters (no paging — the caller windows the result set). */
	private List<Product> rowsFor(String kind, UUID subjectId) {
		if (kind == null) {
			return productRepository.findAllByOrderByCreatedDesc();
		}
		if (subjectId == null) {
			return productRepository.findByKindContaining(Json.kindJson(objectMapper, kind));
		}
		return productRepository.findByKindContainingAndSubjectContaining(Json.kindJson(objectMapper, kind),
				subjectJson(subjectId));
	}

	/**
	 * Stamps each row's first author's display name (one batched account lookup — the
	 * viewer-aware rule shared with the post read: readers see the nickname, staff their
	 * preference; a missing account degrades to null, the ids preserved). Readers have no
	 * person-list API, so the pages resolve the name here instead of client-side.
	 */
	private List<ProductResponse> withAuthorNames(List<ProductResponse> responses) {
		List<Long> authorIds = responses.stream()
			.filter(r -> r.authors() != null)
			.flatMap(r -> r.authors().stream())
			.distinct()
			.toList();
		if (authorIds.isEmpty()) {
			return responses;
		}
		Map<Long, String> names = userLookup.namesFor(authorIds);
		return responses.stream().map(r -> withAuthorName(r, names)).toList();
	}

	/**
	 * The row with its first author's name stamped (unchanged when the name is unknown).
	 */
	private static ProductResponse withAuthorName(ProductResponse r, Map<Long, String> names) {
		Long first = (r.authors() == null || r.authors().isEmpty()) ? null : r.authors().get(0);
		String name = first == null ? null : names.get(first);
		if (name == null) {
			return r;
		}
		return new ProductResponse(r.id(), r.kinds(), r.name(), r.body(), r.authors(), name, r.subjects(),
				r.references(), r.specs(), r.legacyId(), r.created(), r.updated());
	}

	/** The subject's product id as the JSONB containment document ({@code ["uuid"]}). */
	private String subjectJson(UUID subject) {
		return Json.serialize(objectMapper, List.of(subject));
	}

	/**
	 * Whether the row's kinds list contains the kind (tolerant of a missing or malformed
	 * section — the same leniency as {@link #parseSubjects}).
	 */
	private boolean containsKind(Product p, String kindId) {
		return Json.contains(objectMapper, p.getKinds(), kindId);
	}

	/** Blank/null → null (no filter); otherwise the id must be a registered kind. */
	private String resolveKind(String kind) {
		if (kind == null || kind.isBlank()) {
			return null;
		}
		String id = kind.trim();
		if (!ProductTypeRegistry.isRegistered(id)) {
			throw new BadRequestException("Unknown kind: " + id);
		}
		return id;
	}

}
