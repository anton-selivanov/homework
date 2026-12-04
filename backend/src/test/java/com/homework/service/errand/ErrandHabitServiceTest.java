package com.homework.service.errand;

import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.service.assignment.ErrandSource;
import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.product.ProductSource;
import com.homework.service.record.HabitRecorder;
import com.homework.service.record.RecordStateReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Verifies the HABIT completion flow: completion always requires a proof post and is
 * idempotent within a day (the record model's habit state is read back via
 * {@link RecordStateReader}). The streak math itself now lives in the recorder — a
 * completion is one proof product + one append-only completion record, and the streak is
 * derived from those records.
 */
class ErrandHabitServiceTest {

	private final UUID habitErrand = UUID.randomUUID();

	private final UUID proofPost = UUID.randomUUID();

	private ErrandSource errandSource;

	private RecordStateReader stateReader;

	private ProductSource productSource;

	private ReportService reportService;

	private HabitRecorder recorder;

	private ErrandHabitService habitService;

	private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		stateReader = mock(RecordStateReader.class);
		productSource = mock(ProductSource.class);
		reportService = mock(ReportService.class);
		ErrandLookup lookup = new ErrandLookup(errandSource, mock(SubjectAccess.class));
		recorder = mock(HabitRecorder.class);
		habitService = new ErrandHabitService(lookup, mock(ErrandEnricher.class), stateReader, mock(AuditService.class),
				reportService, productSource, recorder);
		when(errandSource.byId(habitErrand)).thenReturn(habitOwnedBy7());
		// 6.1 slice 17: the proof post is resolved through the shared base-row read.
		when(productSource.baseRowById(proofPost)).thenReturn(new Post());
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(long id, String role) {
		User user = new User();
		user.setId(id);
		user.setRole(Role.valueOf(role));
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null,
				List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private Errand habitOwnedBy7() {
		Errand e = new Errand();
		e.setId(habitErrand);
		e.setKind(ErrandKind.HABIT);
		e.setAuthorId(7L);
		return e;
	}

	private Map<UUID, RecordStateReader.HabitState> state(LocalDate lastCompleted, int current, int longest) {
		if (lastCompleted == null) {
			return Map.of();
		}
		return Map.of(habitErrand, new RecordStateReader.HabitState(current, longest, lastCompleted, false));
	}

	@Test
	void completeRequiresAProofPost() {
		authenticateAs(7L, "EDITOR");
		assertThrows(BadRequestException.class, () -> habitService.completeHabit(habitErrand, null));
	}

	@Test
	void completeRequiresAnExistingProofPost() {
		authenticateAs(7L, "EDITOR");
		// 6.1 slice 17: the proof post is resolved through the shared base-row read.
		when(productSource.baseRowById(proofPost))
			.thenThrow(new ResourceNotFoundException("Post not found with id: 42"));
		assertThrows(ResourceNotFoundException.class, () -> habitService.completeHabit(habitErrand, proofPost));
	}

	@Test
	void completeCreatesMissingState() {
		authenticateAs(7L, "EDITOR");
		when(stateReader.habitStates(Set.of(habitErrand))).thenReturn(Map.of());

		habitService.completeHabit(habitErrand, proofPost);

		// A first completion records one tick in the same transaction: one proof product
		// + one append-only completion record (the streak is derived from the record by
		// the recorder).
		verify(recorder).recordHabitTick(eq(habitErrand), isNull(), eq(proofPost), isNull(), eq(1),
				eq(today.atStartOfDay(ZoneOffset.UTC).toInstant()));
	}

	@Test
	void completeIsIdempotentWithinADay() {
		authenticateAs(7L, "EDITOR");
		when(stateReader.habitStates(Set.of(habitErrand))).thenReturn(state(today, 3, 5));

		habitService.completeHabit(habitErrand, proofPost);

		// Already completed today → no-op: no report refresh and nothing recorded.
		verify(reportService, never()).upsertHabitReport(any(Errand.class), any());
		verifyNoInteractions(recorder);
	}

	@Test
	void completeRecordsATickWhenLastCompletedOnAPriorDay() {
		authenticateAs(7L, "EDITOR");
		// A prior day (consecutive or after a gap) is not "today", so the tick lands —
		// the streak reset/growth is derived from the records by the recorder.
		when(stateReader.habitStates(Set.of(habitErrand))).thenReturn(state(today.minusDays(1), 2, 5));

		habitService.completeHabit(habitErrand, proofPost);

		verify(recorder).recordHabitTick(eq(habitErrand), isNull(), eq(proofPost), isNull(), eq(1),
				eq(today.atStartOfDay(ZoneOffset.UTC).toInstant()));
	}

}
