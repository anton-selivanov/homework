package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the specs.seed claiming: every seeded section resolves to the right
 * product/assignment rows, every update carries the seeder's {@code {origin, file}} flag,
 * and a run re-flags rows that already carry an older flag (no idempotency guard — the
 * seeder claims its content).
 */
class SeedFlagStamperTest {

	private JdbcTemplate jdbc;

	private SeedFlagStamper stamper;

	@BeforeEach
	void setUp() {
		jdbc = mock(JdbcTemplate.class);
		stamper = new SeedFlagStamper(jdbc, new ObjectMapper());
	}

	/**
	 * A seed package with one of everything: subject, post, occasion, QUIZ errand (+
	 * quiz).
	 */
	private SeedData fullData() {
		return new SeedData(null, List.of(new SeedData.SubjectSeed("Math", "d", "#000000", 1)),
				List.of(new SeedData.PostSeed("P", "c", "Math", "u")),
				List.of(new SeedData.OccasionSeed("O", "Math", 0, 1, "Room")),
				List.of(new SeedData.ErrandSeed("E", "d", "QUIZ", "u", "u", "Math", 1, null, null, null, null,
						new SeedData.QuizSeed("Bank", true, List.of(), null))),
				null, null, null);
	}

	@Test
	void stampsEveryProductSectionOfASeedPackage() {
		when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

		int stamped = stamper.stamp(fullData(), new SeedFlagSpec("example", "seedfile.json"));

		// The product sections (6) plus the seeded errand's assignment stamp (1).
		assertEquals(7, stamped);
		ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
		verify(jdbc, times(7)).update(sql.capture(), args.capture());

		// In stamp order: posts, occasion base row, errand base row, quiz, questions,
		// subject.
		String[][] expected = { { "kinds @> '[\"post\"]'", "P" }, { "kinds @> '[\"post\"]'", "O" },
				{ "kinds @> '[\"post\"]'", "E" }, { "p.kinds @> '[\"quiz\"]'", "Bank" },
				{ "p.kinds @> '[\"question\"]'", "Bank" }, { "kinds @> '[\"subject\"]'", "Math" } };
		for (int i = 0; i < expected.length; i++) {
			String query = sql.getAllValues().get(i);
			assertTrue(query.contains(expected[i][0]),
					"call " + i + " must hit the " + expected[i][0] + " rows: " + query);
			Object[] callArgs = args.getAllValues().get(i);
			assertEquals("{\"origin\":\"example\",\"file\":\"seedfile.json\"}", String.valueOf(callArgs[0]),
					"call " + i + " must carry the package's seed flag");
			assertEquals(List.of(expected[i][1]), List.of(Arrays.copyOfRange(callArgs, 1, callArgs.length)),
					"call " + i + " must target the right row titles");
		}
	}

	@Test
	void perSeederStampReclaimsRowsAlreadyFlaggedUnderAnotherName() {
		// A row stamped under an older file name must be re-claimed when the admin runs a
		// seeder whose dataset carries the same title.
		when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
		SeedData data = new SeedData(null, null, List.of(new SeedData.PostSeed("P", "c", null, "u")), null, null, null,
				null, null);

		int stamped = stamper.stamp(data, new SeedFlagSpec("package", "example"));

		assertEquals(1, stamped);
		ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
		verify(jdbc).update(sql.capture(), args.capture());
		assertTrue(!sql.getValue().contains("p.specs -> 'seed' IS NULL"),
				"the per-seeder claim must re-flag already-flagged rows (no guard): " + sql.getValue());
		assertEquals("{\"origin\":\"package\",\"file\":\"example\"}", String.valueOf(args.getValue()[0]));
		assertEquals(List.of("P"), List.of(Arrays.copyOfRange(args.getValue(), 1, args.getValue().length)));
	}

	@Test
	void stampsTheAssignmentsOfSeededErrands() {
		// The product stamp runs (6 sections) and then the assignment stamp (1) — the
		// ticket's base link resolves through the product row.
		when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

		int stamped = stamper.stamp(fullData(), new SeedFlagSpec("example", "errands.json"));

		assertEquals(7, stamped);
		ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
		verify(jdbc, times(7)).update(sql.capture(), args.capture());

		// The assignment stamp is the last update (it runs after the product stamp).
		String query = sql.getAllValues().get(6);
		assertTrue(query.contains("UPDATE assignment"), "must update the assignment rows: " + query);
		assertTrue(query.contains("a.references #>> '{base,0}' = b.id::text"),
				"must resolve the ticket through its references.base link: " + query);
		assertTrue(query.contains("b.kinds @> '[\"post\"]'"),
				"must match the errand's [\"post\"] base product: " + query);
		Object[] callArgs = args.getAllValues().get(6);
		assertEquals("{\"origin\":\"example\",\"file\":\"errands.json\"}", String.valueOf(callArgs[0]));
		assertEquals(List.of("E"), List.of(Arrays.copyOfRange(callArgs, 1, callArgs.length)));
	}

}
