package com.homework.seed;

import com.homework.StartupOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;

/**
 * Orchestrates first-boot data seeding — the boot-time entry point: when
 * {@code app.seed.enabled=true} (the dev convenience {@code start.sh} opts into) it runs
 * <b>every seeder</b> in the packages store (in file-name order) through the shared
 * {@link SeedService#run(SeedPackage)}, so a fresh instance starts with all the sample
 * content. Each seeder is idempotent (create-only), so leaving it enabled across restarts
 * is safe.
 *
 * <p>
 * Per D25 seeding is <b>off by default</b> — this runner (the only bean gated by
 * {@code @SeedComponent}) exists only while {@code app.seed.enabled=true}; the seeders
 * and the stamper are plain inert components: they do nothing until invoked, so the
 * admin's per-seeder surface can use them in any environment.
 *
 * <p>
 * <b>Ordering:</b> this runs <i>before</i> {@code MediaIntegrityStartup} (Rule C
 * orphan-file cleanup). Both are {@link ApplicationRunner}s ordered by {@link Order}:
 * this one is {@code StartupOrder.SEED} and that one is
 * {@code StartupOrder.ORPHAN_CLEANUP}. That guarantees any media rows/files the seed data
 * creates already exist when the cleanup computes its "referenced" set, so seeded files
 * can never be mistaken for orphans and deleted.
 */
@Order(StartupOrder.SEED)
@SeedComponent
public class DataInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

	private final SeedPackagesStore seedPackagesStore;

	private final SeedService seedService;

	public DataInitializer(SeedPackagesStore seedPackagesStore, SeedService seedService) {
		this.seedPackagesStore = seedPackagesStore;
		this.seedService = seedService;
	}

	@Override
	public void run(ApplicationArguments args) {
		log.info("=== Initial Data Setup: running every seeder ===");
		for (SeedPackage seedPackage : seedPackagesStore.list()) {
			seedService.run(seedPackage, seedPackagesStore.baseDir(seedPackage.id()));
		}
		log.info("=== Initial Setup Complete ===");
	}

}
