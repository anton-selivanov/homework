package com.homework.seed;

import com.homework.carrier.OccasionRow;
import java.util.UUID;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seeds sample calendar occasions dated relative to today (e.g. "dayOffset: 7" means a
 * week from now), so the demo schedule always looks current.
 *
 * <p>
 * Idempotent: occasions whose title already exists are skipped, so their seeded dates are
 * never rewritten on later startups.
 *
 * <p>
 * Each occasion references a subject by name; the subject must already exist (seeded by
 * {@link SubjectSeeder}, which runs first). If a referenced subject is missing the
 * occasion is skipped with a warning.
 *
 * <p>
 * Each seeded occasion is its {@code post} base row (id space, media home) plus the
 * product row (the content, primary), written through the same {@link ProductWrites} path
 * the occasion service uses.
 */
@Component
public class OccasionSeeder {

	private static final Logger log = LoggerFactory.getLogger(OccasionSeeder.class);

	private static final String DEFAULT_LOCATION = "Room 101";

	private final ProductStore productStore;

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	public OccasionSeeder(ProductStore productStore, ProductSource productSource, ProductWrites productWrites) {
		this.productStore = productStore;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	/** Seeds the given occasions (idempotent: an existing title is skipped). */
	public void seed(List<SeedData.OccasionSeed> occasions) {
		if (occasions == null) {
			return;
		}
		LocalDate today = LocalDate.now();
		// Idempotency: an occasion whose title already exists is skipped, so its seeded
		// dates are never rewritten on later startups.
		Set<String> existingTitles = productSource.occasions()
			.stream()
			.map(OccasionRow::title)
			.collect(Collectors.toSet());

		int created = 0;
		for (SeedData.OccasionSeed seed : occasions) {
			if (existingTitles.contains(seed.title())) {
				log.info("Occasion '{}' already exists - skipping", seed.title());
				continue;
			}
			// Product-primary (6.1 slice 16): the subject is a product row, resolved by
			// name.
			UUID subjectId = productStore.subjectIdByName(seed.subjectName());
			if (subjectId == null) {
				log.warn("Subject '{}' not found for occasion '{}' - skipping", seed.subjectName(), seed.title());
				continue;
			}

			LocalDate start = today.plusDays(seed.dayOffset());
			LocalDate end = today.plusDays(seed.dayOffset() + seed.durationDays() - 1);

			// Product-primary (6.1 slice 17): the occasion's id comes from the
			// post_id_seq sequence and the ["occasion"] product row is the write (the
			// legacy base table went with the post drop).
			String content = "Default calendar event for " + seed.title()
					+ ". This is a placeholder event created during initialization.";
			Instant startAt = start.atStartOfDay(ZoneOffset.UTC).toInstant();
			Instant endAt = end.atTime(23, 59, 59).atZone(ZoneOffset.UTC).toInstant();
			String location = seed.location() != null ? seed.location() : DEFAULT_LOCATION;
			UUID id = productWrites.nextPostId();
			Instant now = Instant.now();
			OccasionRow row = new OccasionRow(id, seed.title(), content, null, subjectId, now, now, startAt, endAt,
					null, location);
			productWrites.writeOccasion(row);
			created++;
			log.info("Created occasion '{}' from {} to {} (id={})", seed.title(), start, end, row.id());
		}
		log.info("Occasions seeded: {} created", created);
	}

}
