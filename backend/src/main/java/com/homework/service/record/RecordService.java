package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.paging.PagedResponse;
import com.homework.dto.record.RecordResponse;
import com.homework.entity.Record;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.RecordRepository;
import com.homework.util.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Read API for {@code record} rows — a paged list and a get-by-id over the 5-table
 * model's fact table (see {@code docs/DATA_MODEL.md} §4.4).
 *
 * <p>
 * Reads only — records are append-only (P6), and the write path (the recorders in this
 * package) is untouched. Filters are applied in memory over the ordered list (the app's
 * list pipelines at this scale, see {@link Paging}). The {@code event} filter is a
 * permissive exact match on the fact name ({@code score} / {@code submission} /
 * {@code completion} / …); a blank event and a missing {@code actor} mean "no filter".
 */
@Service
public class RecordService {

	private final RecordRepository recordRepository;

	private final ObjectMapper objectMapper;

	public RecordService(RecordRepository recordRepository, ObjectMapper objectMapper) {
		this.recordRepository = recordRepository;
		this.objectMapper = objectMapper;
	}

	/**
	 * All records, most recent first (un-paged — the in-memory pipelines such as the
	 * cross-domain search fetch the whole ordered list and window it themselves).
	 */
	@Transactional(readOnly = true)
	public List<RecordResponse> listAll() {
		return recordRepository.findAllByOrderByOccurredDesc()
			.stream()
			.map(r -> RecordResponse.from(r, objectMapper))
			.toList();
	}

	/**
	 * Records, most recent first, windowed into the requested page.
	 * @param event an optional fact name (e.g. {@code "score"}) — only rows with it are
	 * returned; blank/null means all
	 * @param actor an optional person id (the typed edge) — only rows acted on by that
	 * person are returned; null means all
	 * @param assignment an optional assignment id (the detail read) — only rows whose
	 * {@code details.assignmentId} names it are returned; null means all
	 */
	@Transactional(readOnly = true)
	public PagedResponse<RecordResponse> list(String event, Long actor, UUID assignment, int page, int size) {
		List<Record> rows = (actor == null) ? recordRepository.findAllByOrderByOccurredDesc()
				: recordRepository.findByActorOrderByOccurredDesc(actor);
		String resolved = (event == null) ? null : event.trim();
		String resolvedAssignment = (assignment == null) ? null : assignment.toString();
		List<RecordResponse> items = rows.stream()
			.filter(r -> resolved == null || resolved.equals(r.getEvent()))
			.filter(r -> resolvedAssignment == null || assignedTo(r, resolvedAssignment))
			.map(r -> RecordResponse.from(r, objectMapper))
			.toList();
		return Paging.page(items, page, size);
	}

	/**
	 * Whether a record's {@code details} name the given assignment id (the
	 * {@code details.assignmentId} fact — thing-edges are data, D9/P6). Tolerant: a
	 * missing or malformed {@code details} simply does not match.
	 */
	private boolean assignedTo(Record r, String assignmentId) {
		String details = r.getDetails();
		if (details == null || details.isBlank()) {
			return false;
		}
		try {
			return assignmentId.equals(objectMapper.readTree(details).path("assignmentId").asText(null));
		}
		catch (Exception e) {
			return false;
		}
	}

	/**
	 * One record by id.
	 * @throws ResourceNotFoundException if no record has this id (404).
	 */
	@Transactional(readOnly = true)
	public RecordResponse get(UUID id) {
		Record r = recordRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("Record not found: " + id));
		return RecordResponse.from(r, objectMapper);
	}

}
