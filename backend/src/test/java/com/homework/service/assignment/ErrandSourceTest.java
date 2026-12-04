package com.homework.service.assignment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Assignment;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.repository.AssignmentRepository;
import com.homework.service.product.ProductSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link ErrandSource} materialization: a non-QUIZ ticket (no reference) with no quiz
 * tickets present previously NPE'd — {@code quizLegacies} is the immutable
 * {@code Map.of()} and {@code Map.of().get(null)} (a null reference) throws. Regression
 * test for that.
 */
class ErrandSourceTest {

	private final AssignmentRepository assignmentRepository = mock(AssignmentRepository.class);

	private final AssignmentIds assignmentIds = mock(AssignmentIds.class);

	private final ProductSource productSource = mock(ProductSource.class);

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ErrandSource source = new ErrandSource(assignmentRepository, assignmentIds, productSource,
			new ObjectMapper(), jdbcTemplate);

	@Test
	void materializesANonQuizTicketWhenThereAreNoQuizTickets() {
		UUID ticket = UUID.randomUUID();
		UUID errandId = UUID.randomUUID();
		Assignment a = new Assignment();
		a.setId(ticket);
		a.setKinds("[\"habit\"]");
		a.setAssignee(7L);
		// No references → firstReference is null; no quiz tickets → quizLegacies is
		// Map.of().

		when(assignmentRepository.findAllByOrderByCreatedDesc()).thenReturn(List.of(a));
		when(assignmentIds.baseProductIds(any())).thenReturn(Map.of(ticket, errandId));
		when(productSource.baseRowByIds(any())).thenReturn(List.of(base(errandId)));

		List<Errand> errands = source.all();

		assertNotNull(errands);
		assertEquals(1, errands.size());
		Errand e = errands.get(0);
		assertEquals(errandId, e.getId());
		assertEquals(ErrandKind.HABIT, e.getKind());
	}

	private Post base(UUID id) {
		Post p = new Post();
		p.setId(id);
		p.setTitle("a habit errand");
		p.setAuthorId(7L);
		p.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
		p.setUpdatedAt(Instant.parse("2026-01-02T00:00:00Z"));
		return p;
	}

}
