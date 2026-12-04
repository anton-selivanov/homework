package com.homework.service.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.errand.ErrandHabitResponse;
import com.homework.dto.errand.ErrandQuizResponse;
import com.homework.dto.errand.ErrandQuizSubmissionResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.ErrandTaskResponse;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Quiz;
import com.homework.mapper.ErrandMapper;
import com.homework.service.account.UserLookup;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.product.ProductSource;
import com.homework.service.record.RecordStateReader;
import com.homework.service.subject.SubjectLookup;
import com.homework.util.Maps;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns persisted {@link Errand} entities into API {@link ErrandResponse}s by loading the
 * related tasks, and the record model's state views (the checklist's done/proof states,
 * the habit streak, the quiz submission history, the ticket's archive state) in batched
 * reads (no per-errand N+1). Shared by the CRUD service and the task/quiz/habit services
 * so every mutation returns a consistently enriched snapshot.
 */
@Component
public class ErrandEnricher {

	private final ProductSource productSource;

	private final RecordStateReader stateReader;

	private final SubjectLookup subjectLookup;

	private final UserLookup userLookup;

	private final ErrandMapper mapper;

	private final ReportService reportService;

	private final ObjectMapper objectMapper;

	public ErrandEnricher(ProductSource productSource, RecordStateReader stateReader, SubjectLookup subjectLookup,
			UserLookup userLookup, ErrandMapper mapper, ReportService reportService, ObjectMapper objectMapper) {
		this.productSource = productSource;
		this.stateReader = stateReader;
		this.subjectLookup = subjectLookup;
		this.userLookup = userLookup;
		this.mapper = mapper;
		this.reportService = reportService;
		this.objectMapper = objectMapper;
	}

	public List<ErrandResponse> enrich(List<Errand> errands) {
		if (errands == null || errands.isEmpty()) {
			return List.of();
		}
		List<UUID> ids = errands.stream().map(Errand::getId).toList();

		Map<Long, String> userNames = userLookup.namesFor(errands.stream()
			.flatMap(e -> Stream.of(e.getAuthorId(), e.getAssigneeId()))
			.filter(Objects::nonNull)
			.distinct()
			.toList());
		Map<UUID, String> subjectNames = subjectLookup
			.namesFor(errands.stream().map(Errand::getSubjectId).filter(Objects::nonNull).distinct().toList());
		Set<UUID> allIds = Set.copyOf(ids);
		Map<UUID, List<ErrandTaskResponse>> tasksByErrand = tasksFor(ids, stateReader.taskStateArrays(allIds));
		Set<UUID> habitErrandIds = errands.stream()
			.filter(e -> e.getKind() == ErrandKind.HABIT)
			.map(Errand::getId)
			.collect(Collectors.toSet());
		Map<UUID, ErrandHabitResponse> habitByErrand = habitStatesFor(habitErrandIds);
		Map<UUID, ErrandQuizResponse> quizByErrand = quizSummariesFor(errands, stateReader.submissions(allIds));
		Map<UUID, Instant> archivedAtByErrand = stateReader.archivedAt(allIds);
		Map<UUID, UUID> reportPostIds = reportService.latestReportPostIds(ids);

		return errands.stream()
			.map(e -> mapper.toResponse(e, Maps.getOrNull(userNames, e.getAuthorId()),
					Maps.getOrNull(userNames, e.getAssigneeId()), Maps.getOrNull(subjectNames, e.getSubjectId()),
					tasksByErrand.getOrDefault(e.getId(), List.of()), habitByErrand.get(e.getId()),
					quizByErrand.get(e.getId()), reportPostIds.get(e.getId()), archivedAtByErrand.get(e.getId())))
			.toList();
	}

	/** Enriches a single already-loaded errand (e.g. right after a mutation). */
	public ErrandResponse enrichOne(Errand errand) {
		return enrich(List.of(errand)).get(0);
	}

	/**
	 * The ordered checklist of each errand, with each task's done/proof state reassembled
	 * from the checklist's current {@code state} record (the record model's state view) —
	 * the task rows themselves do not carry that state.
	 */
	private Map<UUID, List<ErrandTaskResponse>> tasksFor(List<UUID> errandIds, Map<UUID, String> stateJsonByErrand) {
		Map<UUID, List<ErrandTask>> byErrand = productSource.tasksForErrands(errandIds);
		Map<UUID, List<ErrandTaskResponse>> result = new HashMap<>();
		byErrand.forEach((errandId, tasks) -> {
			Map<UUID, TaskState> stateByTask = stateByTaskOf(stateJsonByErrand.get(errandId));
			result.put(errandId,
					tasks.stream()
						.map(task -> mapper.toTaskResponse(task,
								stateByTask.getOrDefault(task.getId(), new TaskState(task.getId(), false, null))))
						.toList());
		});
		return result;
	}

	/**
	 * The task-state entries of the checklist's current state array (the record's
	 * {@code details.answers}); a task with no entry degrades to not-done.
	 */
	private Map<UUID, TaskState> stateByTaskOf(String stateJson) {
		return TaskState.parse(stateJson, objectMapper)
			.stream()
			.filter(state -> state.id() != null)
			.collect(Collectors.toMap(TaskState::id, Function.identity(), (first, second) -> first));
	}

	/**
	 * The streak state of each HABIT errand, derived from its tick records (the record
	 * model's state view). No ticks degrades to the zero state — a freshly created habit
	 * always served the zero-streak state.
	 */
	private Map<UUID, ErrandHabitResponse> habitStatesFor(Set<UUID> habitErrandIds) {
		if (habitErrandIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, UUID> proofPostIds = reportService.latestProofPostIds(List.copyOf(habitErrandIds));
		Map<UUID, RecordStateReader.HabitState> states = stateReader.habitStates(habitErrandIds);
		Map<UUID, ErrandHabitResponse> result = new HashMap<>();
		habitErrandIds.forEach(errandId -> {
			RecordStateReader.HabitState state = states.get(errandId);
			// No ticks degrades to the zero state a freshly created habit serves.
			result.put(errandId,
					new ErrandHabitResponse(state == null ? 0 : state.currentStreak(),
							state == null ? 0 : state.longestStreak(), state == null ? null : state.lastCompletedAt(),
							state != null && state.doneToday(), proofPostIds.get(errandId)));
		});
		return result;
	}

	private Map<UUID, ErrandQuizResponse> quizSummariesFor(List<Errand> errands,
			Map<UUID, List<RecordStateReader.Submission>> submissionsByErrand) {
		List<Errand> quizErrands = errands.stream().filter(e -> e.getQuizId() != null).toList();
		if (quizErrands.isEmpty()) {
			return Map.of();
		}
		List<UUID> quizIds = quizErrands.stream().map(Errand::getQuizId).distinct().toList();
		// The quiz titles + question counts come from the product table (the bank is
		// product-primary).
		Map<UUID, Quiz> quizzes = productSource.quizzes()
			.stream()
			.filter(q -> q.getId() != null && quizIds.contains(q.getId()))
			.collect(Collectors.toMap(Quiz::getId, Function.identity()));
		Map<UUID, Integer> counts = productSource.questionCountsForQuizzes(quizIds);

		Map<UUID, ErrandQuizResponse> result = new HashMap<>();
		quizErrands.forEach(errand -> {
			UUID quizId = errand.getQuizId();
			Quiz quiz = quizzes.get(quizId);
			// (the record model's submissions, newest first — a take is its score+total
			// fact; "answers present" is inherent in that shape)
			List<RecordStateReader.Submission> subs = submissionsByErrand.getOrDefault(errand.getId(), List.of());
			RecordStateReader.Submission last = subs.isEmpty() ? null : subs.get(0);
			result.put(errand.getId(), new ErrandQuizResponse(quizId, quiz == null ? null : quiz.getTitle(),
					counts.getOrDefault(quizId, 0), Boolean.TRUE.equals(errand.getQuizShuffle()), subs.size(),
					last == null ? null
							: new ErrandQuizSubmissionResponse(0L, last.submittedAt(), last.total(), last.score())));
		});
		return result;
	}

}
