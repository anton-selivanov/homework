package com.homework.seed;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Step 5.1 contract (D25: "the app launches WITHOUT seeding"): the seeding runner exists
 * only while {@code app.seed.enabled} is explicitly {@code true}. The seeders are
 * reachable at boot only through that runner, so its absence is what makes a fresh launch
 * create no seed rows.
 */
class SeedingDisabledByDefaultTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withUserConfiguration(SeedConfig.class);

	@Test
	void seedRunnerIsAbsentWhenTheFlagIsUnset() {
		runner.run(ctx -> assertFalse(ctx.containsBean("seedingMarker")));
	}

	@Test
	void seedRunnerIsPresentWhenSeedingIsExplicitlyEnabled() {
		runner.withPropertyValues("app.seed.enabled=true").run(ctx -> assertTrue(ctx.containsBean("seedingMarker")));
	}

	@Test
	void anUnrelatedFlagValueDoesNotEnableSeeding() {
		runner.withPropertyValues("app.seed.enabled=yes").run(ctx -> assertFalse(ctx.containsBean("seedingMarker")));
	}

	/**
	 * The seeding condition exactly as the {@code @SeedComponent} annotation declares it.
	 */
	@Configuration
	@SeedComponent
	static class SeedConfig {

		@Bean
		String seedingMarker() {
			return "seeding-enabled";
		}

	}

}
