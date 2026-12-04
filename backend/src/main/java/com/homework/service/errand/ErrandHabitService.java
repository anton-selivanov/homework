package com.homework.service.errand;

import com.homework.dto.errand.ErrandResponse;
import com.homework.carrier.Errand;
import java.util.UUID;
import com.homework.carrier.ErrandKind;
import com.homework.exception.BadRequestException;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.product.ProductSource;
import com.homework.service.record.HabitRecorder;
import com.homework.service.record.RecordStateReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;

/**
 * The HABIT errand kind: daily completions with a streak. Completing is idempotent within
 * a day (a second same-day call is a no-op); consecutive-day completions grow the streak,
 * any gap resets it to one. The streak state is the record model's habit view — derived
 * from the habit's tick records (the {@code completion} facts, a {@code reset}
 * un-completing its day) via {@link RecordStateReader}.
 *
 * <p>
 * Every tick lands in the 5-table model (see {@code docs/DATA_MODEL.md}):
 * {@link HabitRecorder} writes one append-only {@code proof} product (the evidence) + one
 * {@code completion} record (the streak derived from records — DATA_MODEL §6), in the
 * same transaction — the record is the work history.
 */
@Service
public class ErrandHabitService {

	private static final Logger log = LoggerFactory.getLogger(ErrandHabitService.class);

	private final ErrandLookup lookup;

	private final ErrandEnricher enricher;

	private final RecordStateReader stateReader;

	private final AuditService auditService;

	private final ReportService reportService;

	private final ProductSource productSource;

	private final HabitRecorder recorder;

	public ErrandHabitService(ErrandLookup lookup, ErrandEnricher enricher, RecordStateReader stateReader,
			AuditService auditService, ReportService reportService, ProductSource productSource,
			HabitRecorder recorder) {
		this.lookup = lookup;
		this.enricher = enricher;
		this.stateReader = stateReader;
		this.auditService = auditService;
		this.reportService = reportService;
		this.productSource = productSource;
		this.recorder = recorder;
	}

	@Transactional
	public ErrandResponse completeHabit(UUID errandId, UUID proofPostId) {
		Errand errand = lookup.requireKind(errandId, ErrandKind.HABIT);
		LocalDate today = LocalDate.now(ZoneOffset.UTC);

		// A proof post is mandatory — a habit counts as "done" only with evidence.
		if (proofPostId == null) {
			throw new BadRequestException("A habit completion needs a proof post");
		}
		// baseRowById carries the 404 contract.
		productSource.baseRowById(proofPostId);

		// Already completed today (the record model's habit state — the newest tick's
		// day,
		// a reset newer than it having cleared it) → no-op.
		RecordStateReader.HabitState state = stateReader.habitStates(Set.of(errandId)).get(errandId);
		if (state != null && today.equals(state.lastCompletedAt())) {
			return enricher.enrichOne(errand); // already completed today
		}

		auditService.log(AuditAction.ERRAND_HABIT_COMPLETE, "Habit " + errandId + " completed");
		log.info("Habit {} completed", errandId);
		reportService.upsertHabitReport(errand, proofPostId);
		// The tick is the record model's fact: one proof product (the evidence) + one
		// append-only completion record, in this transaction. The streak is derived from
		// the habit's tick records by the recorder (the fallback counter below is used
		// only when the assignment cannot be resolved).
		recorder.recordHabitTick(errandId, errand.getAssigneeId(), proofPostId, errand.getTitle(), 1,
				today.atStartOfDay(ZoneOffset.UTC).toInstant());
		return enricher.enrichOne(errand);
	}

}
