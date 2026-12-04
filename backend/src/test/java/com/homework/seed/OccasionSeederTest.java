package com.homework.seed;

import com.homework.carrier.OccasionRow;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies occasion seeding is idempotent by title, that a created occasion carries a
 * valid date window and location (the id from the {@code post_id_seq} sequence, the write
 * through {@code ProductWrites} — 6.1 slice 17), and that an occasion is skipped when its
 * subject is missing.
 */
class OccasionSeederTest {

	private ProductStore productStore;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private OccasionSeeder seeder;

	private List<SeedData.OccasionSeed> occasions;

	private final UUID newOccasionId = UUID.randomUUID();

	private final UUID mathSubjectId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		productStore = mock(ProductStore.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		occasions = List.of(new SeedData.OccasionSeed("Exam", "Math", 7, 1, "Lab"));
		// The occasion's id comes from the post_id_seq sequence (6.1 slice 17).
		when(productWrites.nextPostId()).thenReturn(newOccasionId);
		seeder = new OccasionSeeder(productStore, productSource, productWrites);
	}

	@Test
	void createsOccasionWhenTitleMissing() {
		when(productSource.occasions()).thenReturn(List.of());
		when(productStore.subjectIdByName("Math")).thenReturn(mathSubjectId);

		seeder.seed(occasions);

		ArgumentCaptor<OccasionRow> captor = ArgumentCaptor.forClass(OccasionRow.class);
		verify(productWrites).writeOccasion(captor.capture());
		assertEquals(newOccasionId, captor.getValue().id());
		assertNotNull(captor.getValue().startAt());
		assertNotNull(captor.getValue().endAt());
		assertEquals("Lab", captor.getValue().location());
	}

	@Test
	void skipsOccasionWhenTitleAlreadyExists() {
		when(productSource.occasions()).thenReturn(List
			.of(new OccasionRow(newOccasionId, "Exam", null, null, mathSubjectId, null, null, null, null, null, null)));
		seeder.seed(occasions);
		verify(productWrites, never()).writeOccasion(any(OccasionRow.class));
	}

	@Test
	void skipsOccasionWhenSubjectMissing() {
		when(productSource.occasions()).thenReturn(List.of());
		when(productStore.subjectIdByName("Math")).thenReturn(null);

		seeder.seed(occasions);

		verify(productWrites, never()).writeOccasion(any(OccasionRow.class));
	}

}
