package com.homework.service.occasion;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.subject.SubjectLookup;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.occasion.OccasionCreateRequest;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.occasion.OccasionUpdateRequest;
import com.homework.carrier.OccasionRow;
import com.homework.carrier.Subject;
import com.homework.exception.BadRequestException;
import com.homework.service.post.PostMediaService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.util.Paging;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;

/**
 * Service class for managing schedule occasions.
 *
 * <p>
 * The {@code ["occasion"]} product row (via the {@link OccasionRow} carrier) is the
 * content source of truth — the writes below persist it in the same transaction as the
 * read path expects it.
 */
@Service
public class OccasionService {

	private final AuditService auditService;

	private final SubjectLookup subjectLookup;

	private final SubjectAccess subjectAccess;

	private final ContentModel contentIndex;

	private final PostMediaService postMediaService;

	/**
	 * The read source: the reads below fetch their rows from the {@code product} table.
	 */
	private final ProductSource productSource;

	/**
	 * The write path: every occasion create/update/delete validates its specs against the
	 * occasion kind and persists the product row in the caller's transaction.
	 */
	private final ProductWrites productWrites;

	public OccasionService(AuditService auditService, SubjectLookup subjectLookup, SubjectAccess subjectAccess,
			ContentModel contentIndex, PostMediaService postMediaService, ProductSource productSource,
			ProductWrites productWrites) {
		this.auditService = auditService;
		this.subjectLookup = subjectLookup;
		this.subjectAccess = subjectAccess;
		this.contentIndex = contentIndex;
		this.postMediaService = postMediaService;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	// ------------------------------------------------------------------
	// Reads
	// ------------------------------------------------------------------

	/**
	 * Returns all occasions visible to the current user (parent-subject occasions are
	 * hidden from kids).
	 */
	@Transactional(readOnly = true)
	public List<OccasionResponse> getAllOccasions() {
		List<OccasionRow> occasions = subjectAccess.filterVisible(productSource.occasions(), OccasionRow::subjectId);
		return enrichOccasions(occasions);
	}

	/**
	 * Batched by-id read path for cross-domain consumers (e.g. FavouriteService): the
	 * same pipeline as the list endpoints (visibility, effective color, enrichment), but
	 * ids that are missing or not visible to the viewer are dropped silently instead of
	 * 404/403.
	 */
	@Transactional(readOnly = true)
	public List<OccasionResponse> listByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		List<OccasionRow> visible = subjectAccess.filterVisible(productSource.occasionsByIds(ids),
				OccasionRow::subjectId);
		return toResponses(visible);
	}

	/**
	 * All occasions visible to the current user, optionally restricted to those whose
	 * window (startAt..endAt) overlaps [from, to] (either bound may be null), ordered by
	 * startAt, and windowed into the requested page. The weekly calendar passes one
	 * week's window; any paged occasion list passes none.
	 */
	@Transactional(readOnly = true)
	public PagedResponse<OccasionResponse> getOccasions(Instant from, Instant to, int page, int size) {
		List<OccasionRow> occasions = subjectAccess.filterVisible(productSource.occasions(), OccasionRow::subjectId);
		occasions = occasions.stream()
			.filter(o -> overlaps(o, from, to))
			.sorted(Comparator.comparing(OccasionRow::startAt, Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
		return Paging.page(enrichOccasions(occasions), page, size);
	}

	/** True when the occasion's window overlaps [from, to] (a null bound is open). */
	private static boolean overlaps(OccasionRow occasion, Instant from, Instant to) {
		Instant start = occasion.startAt();
		Instant end = occasion.endAt();
		if (start == null || end == null) {
			return true;
		}
		if (from != null && end.isBefore(from)) {
			return false;
		}
		return to == null || !start.isAfter(to);
	}

	/**
	 * Enriches a batch of (already visibility-scoped) occasions to responses — the read
	 * path other services (e.g. favourites) reuse without re-filtering.
	 */
	public List<OccasionResponse> toResponses(List<OccasionRow> occasions) {
		return enrichOccasions(occasions);
	}

	/**
	 * Returns a single occasion.
	 * @throws ResourceNotFoundException if the occasion does not exist.
	 * @throws AccessDeniedException if a kid reads an occasion under a parent subject
	 * (403).
	 */
	@Transactional(readOnly = true)
	public OccasionResponse getOccasionById(UUID id) {
		// occasionById carries the 404 contract for a missing (or non-occasion) row.
		// id.
		OccasionRow occasion = productSource.occasionById(id);
		subjectAccess.assertSubjectVisible(occasion.subjectId());
		return toResponse(occasion);
	}

	// ------------------------------------------------------------------
	// Enrichment
	// ------------------------------------------------------------------

	/**
	 * Enriches a batch of occasions in one pass, resolving subject colors with a single
	 * query.
	 */
	private List<OccasionResponse> enrichOccasions(List<OccasionRow> occasions) {
		if (occasions == null || occasions.isEmpty()) {
			return List.of();
		}
		Map<UUID, String> subjectColors = fetchSubjectColors(
				occasions.stream().map(OccasionRow::subjectId).filter(Objects::nonNull).distinct().toList());
		return occasions.stream().map(occasion -> {
			OccasionResponse base = toResponse(occasion);
			if (occasion.subjectId() == null) {
				return base;
			}
			String color = subjectColors.get(occasion.subjectId());
			return color != null ? base.withColor(color) : base;
		}).toList();
	}

	private Map<UUID, String> fetchSubjectColors(List<UUID> subjectIds) {
		if (subjectIds == null || subjectIds.isEmpty()) {
			return Map.of();
		}
		// The subject's color is the product's specs.color.
		Map<UUID, String> colors = new java.util.HashMap<>();
		for (Subject subject : productSource.subjects()) {
			if (subject.getId() != null && subjectIds.contains(subject.getId())) {
				colors.put(subject.getId(), subject.getColor());
			}
		}
		return colors;
	}

	// ------------------------------------------------------------------
	// Writes
	// ------------------------------------------------------------------

	/**
	 * Creates a new occasion: a fresh UUID id and the {@code ["occasion"]} product row
	 * are the write.
	 * @throws BadRequestException if the end time is before the start time, or the specs
	 * violate the occasion kind's contract (start is required — D17).
	 */
	@Transactional
	public OccasionResponse createOccasion(OccasionCreateRequest request) {
		requireValidWindow(request.startAt(), request.endAt());
		subjectLookup.require(request.subjectId());
		subjectAccess.assertSubjectVisible(request.subjectId());
		UUID id = productWrites.nextPostId();
		Instant now = Instant.now();
		OccasionRow row = new OccasionRow(id, request.title(), request.description(), null, request.subjectId(), now,
				now, request.startAt(), request.endAt(), request.color(), request.location());
		productWrites.writeOccasion(row);
		auditService.log(AuditAction.OCCASION_CREATE,
				"Occasion created: id=" + row.id() + " title=\"" + row.title() + "\"");
		contentIndex.upsertOccasion(row.id(), row.content());
		return toResponse(row);
	}

	/**
	 * Updates an existing occasion. A {@code null} field is left unchanged; a non-null
	 * value overwrites it (a blank title is ignored — see
	 * {@link com.homework.util.PartialUpdate}).
	 * @throws ResourceNotFoundException if the occasion does not exist.
	 * @throws BadRequestException if the resulting window has an end before its start.
	 */
	@Transactional
	public OccasionResponse updateOccasion(UUID id, OccasionUpdateRequest request) {
		OccasionRow existing = productSource.occasionById(id);
		subjectAccess.assertSubjectVisible(existing.subjectId());

		// Carriers and DTOs both use Instant; compare in that space directly.
		requireValidWindow(request.startAt() != null ? request.startAt() : existing.startAt(),
				request.endAt() != null ? request.endAt() : existing.endAt());

		String title = request.title() != null && !request.title().isBlank() ? request.title() : existing.title();
		// The shared PUT convention (PartialUpdate.required/present), merged by hand on
		// the immutable carrier.
		String content = request.description() != null ? request.description() : existing.content();
		Instant startAt = request.startAt() != null ? request.startAt() : existing.startAt();
		Instant endAt = request.endAt() != null ? request.endAt() : existing.endAt();
		String color = request.color() != null ? request.color() : existing.color();
		String location = request.location() != null ? request.location() : existing.location();
		UUID subjectId = existing.subjectId();
		if (request.subjectId() != null) {
			subjectLookup.requireIfPresent(request.subjectId());
			subjectAccess.assertSubjectVisible(request.subjectId());
			subjectId = request.subjectId();
		}

		// The product row is the write — re-validate the merged specs and upsert under
		// the same stable id.
		OccasionRow updated = new OccasionRow(id, title, content, existing.authorId(), subjectId, existing.createdAt(),
				Instant.now(), startAt, endAt, color, location);
		productWrites.writeOccasion(updated);
		auditService.log(AuditAction.OCCASION_UPDATE,
				"Occasion updated: id=" + id + " title=\"" + updated.title() + "\"");
		contentIndex.upsertOccasion(id, updated.content());
		return toResponse(updated);
	}

	/**
	 * Deletes an occasion.
	 * @throws ResourceNotFoundException if the occasion does not exist.
	 */
	@Transactional
	public void deleteOccasion(UUID id) {
		OccasionRow existing = productSource.occasionById(id);
		subjectAccess.assertSubjectVisible(existing.subjectId());
		postMediaService.deleteAllForPost(id);
		// The product row is the delete.
		productWrites.deletePostRow(id);
		contentIndex.removeOccasion(id);
		auditService.log(AuditAction.OCCASION_DELETE,
				"Occasion deleted: id=" + id + " title=\"" + existing.title() + "\"");
	}

	/**
	 * Maps the carrier to a response, resolving the effective display color: the
	 * subject's color when the occasion has a {@code subjectId}, otherwise the occasion's
	 * own color.
	 */
	private OccasionResponse toResponse(OccasionRow occasion) {
		OccasionResponse base = new OccasionResponse(occasion.id(), occasion.title(), occasion.content(),
				occasion.startAt(), occasion.endAt(), occasion.color(), occasion.location(), occasion.subjectId());
		if (occasion.subjectId() == null) {
			return base;
		}
		// The subject's color is the product's specs.color.
		return productSource.subjects()
			.stream()
			.filter(subject -> occasion.subjectId().equals(subject.getId()))
			.map(subject -> base.withColor(subject.getColor()))
			.findFirst()
			.orElse(base);
	}

	/**
	 * Rejects occasions whose end time precedes their start time (compared as instants).
	 */
	private static void requireValidWindow(Instant start, Instant end) {
		if (start != null && end != null && end.isBefore(start)) {
			throw new BadRequestException("End time must not be before start time");
		}
	}

}
