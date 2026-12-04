package com.homework.seed;

import com.homework.carrier.Errand;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.awareness.reports.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates the errand <em>autoreports</em> — the system-generated report posts (see
 * {@link ReportService}) that mirror each errand's live work (the SIMPLE checklist, the
 * QUIZ scores, the HABIT streak). Runs after {@link ErrandSeeder} so the errands and
 * their state exist. It reuses the real report generation, so a seeded report is exactly
 * what the app would produce for that errand.
 *
 * <p>
 * Idempotent: {@link ReportService} upserts (creates or refreshes) the errand's report,
 * so a re-run refreshes it in place rather than duplicating. Only errands marked
 * {@code report=true} in the seeder's package are generated (the rest are left alone).
 */
@Component
public class ReportSeeder {

	private static final Logger log = LoggerFactory.getLogger(ReportSeeder.class);

	private final ErrandSource errandSource;

	private final ReportService reportService;

	public ReportSeeder(ErrandSource errandSource, ReportService reportService) {
		this.errandSource = errandSource;
		this.reportService = reportService;
	}

	/** Generates an autoreport for each errand seeded with {@code report=true}. */
	public void seed(List<SeedData.ErrandSeed> errands) {
		if (errands == null || errands.isEmpty()) {
			return;
		}
		Map<String, Errand> byTitle = new HashMap<>();
		for (Errand errand : errandSource.all()) {
			if (errand.getTitle() != null) {
				byTitle.putIfAbsent(errand.getTitle(), errand);
			}
		}
		int generated = 0;
		for (SeedData.ErrandSeed seed : errands) {
			if (!Boolean.TRUE.equals(seed.report())) {
				continue;
			}
			Errand errand = byTitle.get(seed.title());
			if (errand == null) {
				log.warn("Autoreport for errand '{}' - errand not found, skipping", seed.title());
				continue;
			}
			// The report body is derived from the errand's live state, per its kind.
			switch (errand.getKind()) {
				case SIMPLE -> reportService.upsertSimpleReport(errand);
				case QUIZ -> reportService.upsertQuizReport(errand);
				case HABIT -> reportService.upsertHabitReport(errand, null);
				default -> log.warn("Autoreport for errand '{}' kind {} not supported", seed.title(), errand.getKind());
			}
			generated++;
			log.info("Generated autoreport for errand '{}' (id={})", seed.title(), errand.getId());
		}
		log.info("Autoreports seeded: {} generated", generated);
	}

}
