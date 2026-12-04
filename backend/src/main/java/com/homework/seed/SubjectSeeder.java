package com.homework.seed;

import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductWrites;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Seeds the default study subjects (idempotent: existing subjects are skipped).
 */
@Component
public class SubjectSeeder {

	private static final Logger log = LoggerFactory.getLogger(SubjectSeeder.class);

	private final ProductStore productStore;

	private final ProductWrites productWrites;

	public SubjectSeeder(ProductStore productStore, ProductWrites productWrites) {
		this.productStore = productStore;
		this.productWrites = productWrites;
	}

	/** Seeds the given subjects (idempotent: an existing subject name is skipped). */
	public void seed(List<SeedData.SubjectSeed> subjects) {
		if (subjects == null) {
			return;
		}
		for (SeedData.SubjectSeed seed : subjects) {
			// Idempotency on the product surface: a subject whose name already has a
			// product row is skipped.
			if (productStore.subjectExists(seed.name())) {
				log.info("Subject '{}' already exists - skipping", seed.name());
				continue;
			}
			// Product-primary: a fresh product id, the row written straight to product
			// (the shared upsert) in this seed transaction.
			UUID id = productWrites.nextSubjectId();
			productStore.upsertSubjectRow(new ProductStore.SubjectUpsert(id, seed.name(), seed.description(),
					seed.orderNumber(), seed.color(), false));
			log.info("Created subject '{}' (id={})", seed.name(), id);
		}
	}

}
