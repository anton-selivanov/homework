package com.homework.service.assignment;

import com.homework.dto.assignment.AssignmentResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.entity.Assignment;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.AssignmentRepository;
import com.homework.util.Paging;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read API for {@code assignment} rows — a paged list and a get-by-id over the 5-table
 * model's ticket table (see {@code docs/DATA_MODEL.md} §4.3).
 *
 * <p>
 * Reads only — every errand write keeps the ticket in step in the caller's transaction.
 * Filters are applied in memory over the ordered list (the app's list pipelines at this
 * scale, see {@link Paging}). The {@code kind} filter is deliberately permissive — an
 * exact match against the row's {@code kinds} list — because the assignment kinds
 * ({@code habit} / {@code quiz-take} / {@code task-do}) are not in the registry's product
 * kind registry; a blank kind and a missing {@code assignee} mean "no filter".
 *
 * <p>
 * The responses stamp the {@code legacyId} field ({@link AssignmentIds}) so the frontend
 * can still navigate and delete by the base product id.
 */
@Service
public class AssignmentService {

	private final AssignmentRepository assignmentRepository;

	private final ObjectMapper objectMapper;

	private final AssignmentIds ids;

	public AssignmentService(AssignmentRepository assignmentRepository, ObjectMapper objectMapper, AssignmentIds ids) {
		this.assignmentRepository = assignmentRepository;
		this.objectMapper = objectMapper;
		this.ids = ids;
	}

	/**
	 * All assignments, newest first (un-paged — the in-memory pipelines such as the
	 * cross-domain search fetch the whole ordered list and window it themselves).
	 */
	@Transactional(readOnly = true)
	public List<AssignmentResponse> listAll() {
		List<Assignment> rows = assignmentRepository.findAllByOrderByCreatedDesc();
		Map<UUID, UUID> bases = ids.baseProductIds(rows.stream().map(Assignment::getId).toList());
		return rows.stream().map(a -> AssignmentResponse.from(a, objectMapper, bases.get(a.getId()))).toList();
	}

	/**
	 * Assignments, newest first, windowed into the requested page.
	 * @param kind an optional kind id (e.g. {@code "habit"}) — only rows whose
	 * {@code kinds} list contains it are returned; blank/null means all
	 * @param assignee an optional person id (the typed edge) — only rows held by that
	 * person are returned; null means all
	 */
	@Transactional(readOnly = true)
	public PagedResponse<AssignmentResponse> list(String kind, Long assignee, int page, int size) {
		List<Assignment> rows = (assignee == null) ? assignmentRepository.findAllByOrderByCreatedDesc()
				: assignmentRepository.findByAssigneeOrderByCreatedDesc(assignee);
		String resolved = (kind == null) ? null : kind.trim();
		List<Assignment> visible = rows.stream().filter(a -> resolved == null || kindsContain(a, resolved)).toList();
		Map<UUID, UUID> bases = ids.baseProductIds(visible.stream().map(Assignment::getId).toList());
		List<AssignmentResponse> items = visible.stream()
			.map(a -> AssignmentResponse.from(a, objectMapper, bases.get(a.getId())))
			.toList();
		return Paging.page(items, page, size);
	}

	/**
	 * One assignment by id.
	 * @throws ResourceNotFoundException if no assignment has this id (404).
	 */
	@Transactional(readOnly = true)
	public AssignmentResponse get(UUID id) {
		Assignment a = assignmentRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + id));
		return AssignmentResponse.from(a, objectMapper, ids.baseProductId(id));
	}

	/**
	 * One assignment by its base product id (the detail read: the route carries the base
	 * product id the write path travels). Resolves the stable assignment id through the
	 * ticket's {@code references.base} link ({@link AssignmentIds#assignmentIdFor}).
	 * @throws ResourceNotFoundException when no assignment maps to this base id (404).
	 */
	@Transactional(readOnly = true)
	public AssignmentResponse getByBaseProductId(UUID baseProductId) {
		UUID id = ids.assignmentIdFor(baseProductId);
		if (id == null) {
			throw new ResourceNotFoundException("No assignment for base product id: " + baseProductId);
		}
		Assignment a = assignmentRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + id));
		return AssignmentResponse.from(a, objectMapper, baseProductId);
	}

	/**
	 * True when the row's parsed {@code kinds} list contains the given kind id (exact
	 * match).
	 */
	private boolean kindsContain(Assignment a, String kind) {
		List<String> kinds = AssignmentResponse.from(a, objectMapper, null).kinds();
		return (kinds != null) && kinds.contains(kind);
	}

}
