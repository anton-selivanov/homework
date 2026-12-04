package com.homework.seed;

import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies subject seeding is idempotent (existing subjects are skipped) and that a
 * created subject carries the seeded fields.
 */
class SubjectSeederTest {

	private ProductStore productStore;

	private ProductWrites productWrites;

	private SubjectSeeder seeder;

	private List<SeedData.SubjectSeed> subjects;

	@BeforeEach
	void setUp() {
		productStore = mock(ProductStore.class);
		productWrites = mock(ProductWrites.class);
		subjects = List.of(new SeedData.SubjectSeed("Math", "desc", "#111111", 1));
		seeder = new SubjectSeeder(productStore, productWrites);
	}

	@Test
	void createsMissingSubjectWithMappedFields() {
		when(productStore.subjectExists("Math")).thenReturn(false);
		when(productWrites.nextSubjectId()).thenReturn(UUID.randomUUID());

		seeder.seed(subjects);

		ArgumentCaptor<ProductStore.SubjectUpsert> captor = ArgumentCaptor.forClass(ProductStore.SubjectUpsert.class);
		verify(productStore).upsertSubjectRow(captor.capture());
		ProductStore.SubjectUpsert saved = captor.getValue();
		assertEquals("Math", saved.name());
		assertEquals("desc", saved.description());
		assertEquals("#111111", saved.color());
		assertEquals(Integer.valueOf(1), saved.orderNumber());
	}

	@Test
	void skipsSubjectThatAlreadyExists() {
		when(productStore.subjectExists("Math")).thenReturn(true);
		seeder.seed(subjects);
		verify(productStore, never()).upsertSubjectRow(any(ProductStore.SubjectUpsert.class));
	}

}
