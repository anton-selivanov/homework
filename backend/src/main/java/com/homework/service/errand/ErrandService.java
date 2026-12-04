package com.homework.service.errand;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.errand.ErrandCreateRequest;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.ErrandUpdateRequest;
import com.homework.carrier.ContentBase;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.mapper.ErrandMapper;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.security.CurrentUser;
import com.homework.security.ErrandSeal;
import org.springframework.security.access.AccessDeniedException;
import com.homework.carrier.Post;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectLookup;
import com.homework.util.Paging;
import com.homework.util.PartialUpdate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * CRUD for errands: listing (filtered/sorted/visibility-scoped), create, partial update,
 * and delete. Deletion is an explicit cascade (plain id FKs, no JPA associations) — every
 * child row is removed before the parent. The kind-specific mutations live in the sibling
 * services ({@link ErrandTaskService}, {@link ErrandQuizService},
 * {@link ErrandHabitService}); lookups and response enrichment are shared via
 * {@link ErrandLookup} and {@link ErrandEnricher}.
 */
@Service
public class ErrandService {

	private static final Logger log = LoggerFactory.getLogger(ErrandService.class);

	private final ErrandSource source;

	private final ErrandLookup lookup;

	private final ErrandEnricher enricher;

	private final ErrandMapper mapper;

	private final PersonRepository personRepository;

	private final PersonUserMapper personUserMapper;

	private final AuditService auditService;

	private final SubjectLookup subjectLookup;

	private final ContentModel contentIndex;

	private final ErrandDeletion deletion;

	private final ProductWrites productWrites;

	private final ProductSource productSource;

	private final AssignmentWrites assignmentWrites;

	public ErrandService(ErrandSource source, ErrandLookup lookup, ErrandEnricher enricher, ErrandMapper mapper,
			PersonRepository personRepository, PersonUserMapper personUserMapper, AuditService auditService,
			SubjectLookup subjectLookup, ContentModel contentIndex, ErrandDeletion deletion,
			ProductWrites productWrites, ProductSource productSource, AssignmentWrites assignmentWrites) {
		this.source = source;
		this.lookup = lookup;
		this.enricher = enricher;
		this.mapper = mapper;
		this.personRepository = personRepository;
		this.personUserMapper = personUserMapper;
		this.auditService = auditService;
		this.subjectLookup = subjectLookup;
		this.contentIndex = contentIndex;
		this.deletion = deletion;
		this.productWrites = productWrites;
		this.productSource = productSource;
		this.assignmentWrites = assignmentWrites;
	}

	/**
	 * Lists errands (newest first), optionally filtered by kind and by
	 * subject/owner/assignee. At this scale the list is fetched once and filtered in
	 * memory rather than with a query per filter. This un-paged variant serves
	 * cross-domain readers (search), which need the full filtered list; the paged variant
	 * below is the client's infinite-scroll contract.
	 */
	@Transactional(readOnly = true)
	public List<ErrandResponse> list(ErrandKind kind, UUID subjectId, Long ownerId, Long assigneeId) {
		return filteredResponses(kind, subjectId, ownerId, assigneeId);
	}

	/**
	 * Lists errands as a page (the client's infinite-scroll contract). The full pipeline
	 * runs first — kind, subject, owner, assignee, then the optional archived flag and
	 * sort on the enriched responses — and the result is windowed into the requested
	 * page.
	 * @param archived null = active and archived alike; true = archived only; false =
	 * active only.
	 * @param sort "dueDate" = due date ascending (no due date last, ties newest-first —
	 * the list page's sort); anything else = newest first (createdAt desc).
	 * @param page the 0-based page.
	 * @param size the page size (clamped by {@link Paging}).
	 */
	@Transactional(readOnly = true)
	public PagedResponse<ErrandResponse> list(ErrandKind kind, UUID subjectId, Long ownerId, Long assigneeId,
			Boolean archived, String sort, int page, int size) {
		List<ErrandResponse> responses = filteredResponses(kind, subjectId, ownerId, assigneeId);
		return Paging.page(sortResponses(filterArchived(responses, archived), sort), page, size);
	}

	/**
	 * The shared list pipeline both {@code list} variants run: the kind/subject/
	 * owner/assignee filters, the viewer's subject visibility, and enrichment (newest
	 * first).
	 */
	private List<ErrandResponse> filteredResponses(ErrandKind kind, UUID subjectId, Long ownerId, Long assigneeId) {
		lookup.assertVisibleSubjectId(subjectId);
		List<Errand> errands = source.all()
			.stream()
			.filter(e -> kind == null || e.getKind() == kind)
			.filter(e -> subjectId == null || Objects.equals(e.getSubjectId(), subjectId))
			.filter(e -> ownerId == null || Objects.equals(e.getAuthorId(), ownerId))
			.filter(e -> assigneeId == null || Objects.equals(e.getAssigneeId(), assigneeId))
			.sorted(Comparator.comparing(Errand::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
			.toList();
		return enricher.enrich(lookup.filterVisible(errands));
	}

	/** Keeps only archived or only active errands (null = both). */
	private static List<ErrandResponse> filterArchived(List<ErrandResponse> responses, Boolean archived) {
		if (archived == null) {
			return responses;
		}
		return responses.stream()
			.filter(r -> Boolean.TRUE.equals(archived) ? r.archivedAt() != null : r.archivedAt() == null)
			.toList();
	}

	/**
	 * Orders for a stable page: "dueDate" = due ascending (nulls last, ties
	 * newest-first); else newest-first.
	 */
	private static List<ErrandResponse> sortResponses(List<ErrandResponse> responses, String sort) {
		if ("dueDate".equalsIgnoreCase(sort)) {
			return responses.stream()
				.sorted(Comparator.comparing(ErrandResponse::dueAt, Comparator.nullsLast(Comparator.naturalOrder()))
					.thenComparing(ErrandResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
				.toList();
		}
		return responses.stream()
			.sorted(Comparator.comparing(ErrandResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
			.toList();
	}

	@Transactional(readOnly = true)
	public ErrandResponse get(UUID id) {
		return enricher.enrichOne(lookup.require(id));
	}

	/**
	 * Batched by-id read path for cross-domain consumers (e.g. FavouriteService): the
	 * same pipeline as {@link #get(Long)} (staff-only scope, visibility, enrichment), but
	 * ids that are missing or invisible are dropped silently instead of 403/404.
	 * Staff-only by construction: a READER gets an empty list, not an error.
	 */
	@Transactional(readOnly = true)
	public List<ErrandResponse> listByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		return enricher.enrich(lookup.filterVisible(source.byIds(ids)));
	}

	@Transactional
	public ErrandResponse create(ErrandCreateRequest req) {
		User user = CurrentUser.current();
		requireStaffUser(req.assigneeId());
		lookup.assertVisibleSubjectId(req.subjectId());
		subjectLookup.require(req.subjectId());
		validateRecurrence(Boolean.TRUE.equals(req.isRecurring()), req.recurrenceRule());

		Errand errand = mapper.toEntity(req);
		errand.setAuthorId(user.getId());
		if (errand.getAssigneeId() == null) {
			errand.setAssigneeId(user.getId());
		}
		errand.setIsRecurring(Boolean.TRUE.equals(req.isRecurring()));
		if (!Boolean.TRUE.equals(errand.getIsRecurring())) {
			errand.setRecurrenceRule(null);
		}
		// Product-primary: the errand base row's UUID id is a fresh UUID and the row
		// is written straight to product.
		ContentBase savedBase = baseOf(errand);
		savedBase.setId(productWrites.nextPostId());
		Instant now = Instant.now();
		savedBase.setCreatedAt(now);
		savedBase.setUpdatedAt(now);
		Errand saved = withBase(errand, savedBase);
		// (a fresh HABIT has no tick records — the enricher degrades to the zero state)
		// The content (the post base product) and the ticket (the assignment) persist in
		// this same transaction.
		productWrites.writePost(savedBase);
		assignmentWrites.writeErrand(saved);
		auditService.log(user, AuditAction.ERRAND_CREATE,
				"Errand created: id=" + saved.getId() + " kind=" + saved.getKind());
		log.info("Errand created: id={} kind={}", saved.getId(), saved.getKind());
		contentIndex.upsertErrand(saved.getId(), saved.getContent());
		return enricher.enrichOne(saved);
	}

	@Transactional
	public ErrandResponse update(UUID id, ErrandUpdateRequest req) {
		Errand errand = lookup.require(id);
		ErrandSeal.assertCanEdit(errand);
		if (req.assigneeId() != null) {
			requireStaffUser(req.assigneeId());
		}
		if (req.ownerId() != null) {
			requireStaffUser(req.ownerId());
		}
		lookup.assertVisibleSubjectId(req.subjectId());
		subjectLookup.requireIfPresent(req.subjectId());
		if (req.kind() != null) {
			errand.setKind(req.kind());
		}

		PartialUpdate.required(req.title(), errand::setTitle);
		if (req.description() != null) {
			errand.setContent(req.description());
		}
		PartialUpdate.present(req.assigneeId(), errand::setAssigneeId);
		PartialUpdate.present(req.ownerId(), errand::setAuthorId);
		PartialUpdate.present(req.subjectId(), errand::setSubjectId);
		PartialUpdate.present(req.dueAt(), errand::setDueAt);
		if (req.isRecurring() != null) {
			errand.setIsRecurring(req.isRecurring());
		}
		if (req.recurrenceRule() != null) {
			errand.setRecurrenceRule(req.recurrenceRule());
		}

		// Normalise recurrence: a non-recurring errand carries no rule; a
		// recurring one must carry a valid cron rule.
		if (!Boolean.TRUE.equals(errand.getIsRecurring())) {
			errand.setRecurrenceRule(null);
		}
		else {
			validateRecurrence(true, errand.getRecurrenceRule());
		}

		// The product row is the write — re-validate the merged specs and upsert under
		// the same stable id.
		Post savedBase = productSource.baseRowById(id);
		savedBase.setTitle(errand.getTitle());
		savedBase.setContent(errand.getContent());
		savedBase.setAuthorId(errand.getAuthorId());
		savedBase.setSubjectId(errand.getSubjectId());
		// Re-stamp the content and the ticket in this same transaction.
		productWrites.writePost(savedBase);
		assignmentWrites.writeErrand(errand);
		auditService.log(AuditAction.ERRAND_UPDATE, "Errand updated: id=" + id);
		log.info("Errand updated: id={}", id);
		contentIndex.upsertErrand(id, errand.getContent());
		return enricher.enrichOne(errand);
	}

	@Transactional
	public void delete(UUID id) {
		Errand errand = lookup.require(id);
		ErrandSeal.assertCanEdit(errand);
		deletion.cascade(id);
		// Remove the rows the write path created (the assignment ticket + the post base
		// product).
		assignmentWrites.removeErrand(id);
		productWrites.deletePostRow(id);
		auditService.log(AuditAction.ERRAND_DELETE, "Errand deleted: id=" + id);
		log.info("Errand deleted: id={}", id);
	}

	/**
	 * Archives the errand's current instance (owner/ADMIN only): stamps
	 * {@code specs.archivedAt} on the errand's ticket (the assignment). A
	 * <b>recurring</b> errand is never hidden — its due date advances to the next cron
	 * occurrence, so it stays in the assignee's list for the next cycle. A
	 * <b>non-recurring</b> errand has no next occurrence — the stamped instance is what
	 * hides it from the default list (visible again under the "Archived" filter). The
	 * archived instance itself is kept in the record model's state history.
	 */
	@Transactional
	public ErrandResponse archive(UUID id) {
		Errand errand = lookup.require(id);
		assertCanArchive(errand);
		Instant archivedAt = Instant.now();

		String detail = "Errand archived: id=" + id;
		if (Boolean.TRUE.equals(errand.getIsRecurring())) {
			Instant next = nextOccurrence(errand);
			// A recurring errand stays visible — its due advances to the next cron
			// occurrence (the ticket's specs.due, re-stamped below with the archive
			// intent).
			errand.setDueAt(next);
			detail += " dueAt->" + next;
		}
		// The ticket's own specs.archivedAt is the archive state — stamped here with the
		// explicit intent.
		assignmentWrites.writeArchive(errand, archivedAt);
		auditService.log(AuditAction.ERRAND_ARCHIVE, detail);
		log.info("Errand archived: id={}", id);
		return enricher.enrichOne(errand);
	}

	/**
	 * Un-archives the errand's current instance (makes a hidden non-recurring errand
	 * visible again; a recurring one was never hidden). Owner/ADMIN only.
	 */
	@Transactional
	public ErrandResponse unarchive(UUID id) {
		Errand errand = lookup.require(id);
		assertCanArchive(errand);
		// The ticket's own specs.archivedAt is the archive state — cleared here with the
		// explicit intent.
		assignmentWrites.writeArchive(errand, null);
		auditService.log(AuditAction.ERRAND_UNARCHIVE, "Errand unarchived: id=" + id);
		log.info("Errand unarchived: id={}", id);
		return enricher.enrichOne(errand);
	}

	/**
	 * The errand's next occurrence after now, per its (validated at write time) 6-field
	 * cron rule.
	 */
	private Instant nextOccurrence(Errand errand) {
		String rule = errand.getRecurrenceRule();
		try {
			ZonedDateTime next = CronExpression.parse(rule).next(ZonedDateTime.now(ZoneOffset.UTC).plusSeconds(1));
			if (next != null) {
				return next.toInstant();
			}
		}
		catch (IllegalArgumentException ex) {
			// fall through to 400 below
		}
		throw new BadRequestException("Invalid recurrence rule (expected a 6-field cron expression): " + rule);
	}

	/** Only the owner or an ADMIN may archive/unarchive an errand (403 otherwise). */
	private void assertCanArchive(Errand errand) {
		User me = CurrentUser.current();
		boolean admin = me.getRole() == Role.ADMIN;
		boolean owner = errand.getAuthorId() != null && errand.getAuthorId().equals(me.getId());
		if (!admin && !owner) {
			throw new AccessDeniedException("Only the owner or an admin can archive this errand");
		}
	}

	/** Resolves an id (if non-null) to a staff user, or throws 404 / 400. */
	private User requireStaffUser(Long id) {
		if (id == null) {
			return null;
		}
		User user = personRepository.findById(id)
			.map(personUserMapper::toUser)
			.filter(Objects::nonNull)
			.orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
		if (user.getRole() == null || !user.getRole().isStaff()) {
			throw new BadRequestException("User " + user.getUsername() + " is not a staff (EDITOR/ADMIN) user");
		}
		return user;
	}

	/** Validates a recurring errand carries a parseable 6-field cron rule. */
	private void validateRecurrence(boolean recurring, String rule) {
		if (!recurring) {
			return;
		}
		if (rule == null || rule.isBlank()) {
			throw new BadRequestException("A recurrence rule (cron) is required for recurring errands");
		}
		try {
			CronExpression.parse(rule);
		}
		catch (IllegalArgumentException ex) {
			throw new BadRequestException("Invalid recurrence rule (expected a 6-field cron expression): " + rule);
		}
	}

	/**
	 * A plain base row (id space, media home, content-search home) with the carrier's
	 * fields — a content base row, not yet ticketed.
	 */
	private static ContentBase baseOf(Errand errand) {
		ContentBase base = new ContentBase();
		base.setTitle(errand.getTitle());
		base.setContent(errand.getContent());
		base.setAuthorId(errand.getAuthorId());
		base.setSubjectId(errand.getSubjectId());
		return base;
	}

	/** The carrier stamped with the persisted base row's id and audit timestamps. */
	private static Errand withBase(Errand errand, ContentBase savedBase) {
		errand.setId(savedBase.getId());
		errand.setCreatedAt(savedBase.getCreatedAt());
		errand.setUpdatedAt(savedBase.getUpdatedAt());
		return errand;
	}

}
