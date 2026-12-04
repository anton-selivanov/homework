package com.homework.seed;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The boot runner runs every seeder in the packages store (in store order), each through
 * the shared {@link SeedService} — the per-seeder sequence (transaction, rollback, claim,
 * audit) is pinned by {@code SeedServiceTest}.
 */
class DataInitializerTest {

	private SeedPackagesStore seedPackagesStore;

	private SeedService seedService;

	private DataInitializer initializer;

	private final SeedPackage first = new SeedPackage("a", "A", "d", null);

	private final SeedPackage second = new SeedPackage("b", "B", "d", null);

	@BeforeEach
	void setUp() {
		seedPackagesStore = mock(SeedPackagesStore.class);
		seedService = mock(SeedService.class);
		initializer = new DataInitializer(seedPackagesStore, seedService);
	}

	@Test
	void runsEverySeederInStoreOrder() {
		when(seedPackagesStore.list()).thenReturn(List.of(first, second));

		initializer.run(null);

		verify(seedService).run(first, null);
		verify(seedService).run(second, null);
	}

	@Test
	void aFailedSeederRunPropagates() {
		when(seedPackagesStore.list()).thenReturn(List.of(first));
		when(seedService.run(first, null)).thenThrow(new IllegalStateException("Seeding failed"));

		assertThrows(IllegalStateException.class, () -> initializer.run(null));
	}

}
