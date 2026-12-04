package com.homework.seed;

import com.homework.service.assignment.ErrandSource;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostService;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The seed drop cascade: removes the content the {@link SeedFlagStamper} flagged in
 * {@code specs.seed} in FK-safe order (questions → errands → quizzes → posts/occasions →
 * subjects), each domain service owning its row's removal (media, reports, state records,
 * the content index, the product row). The match sets are read through the owning read
 * families ({@code ProductStore}'s product reads, {@code ErrandSource}'s assignment
 * reads) — the seed layer itself never touches the tables (the *Store / *Source rule).
 *
 * <p>
 * Idempotent: a drop with nothing flagged removes nothing and reports zero rows.
 */
@Component
public class SeedDrop {

	private static final Logger log = LoggerFactory.getLogger(SeedDrop.class);

	private final ProductStore productStore;

	private final ProductWrites productWrites;

	private final ErrandSource errandSource;

	private final PostService postService;

	private final OccasionService occasionService;

	private final ErrandService errandService;

	private final SubjectService subjectService;

	public SeedDrop(ProductStore productStore, ProductWrites productWrites, ErrandSource errandSource,
			PostService postService, OccasionService occasionService, ErrandService errandService,
			SubjectService subjectService) {
		this.productStore = productStore;
		this.productWrites = productWrites;
		this.errandSource = errandSource;
		this.postService = postService;
		this.occasionService = occasionService;
		this.errandService = errandService;
		this.subjectService = subjectService;
	}

	/**
	 * Drops the flagged content in FK-safe order.
	 * @return the number of flagged rows removed (0 when nothing is flagged)
	 */
	public long drop() {
		return drop(null);
	}

	/**
	 * Drops the flagged content in FK-safe order — all seeders when {@code file} is null,
	 * else the one seeder whose {@code specs.seed.file} matches.
	 */
	public long drop(String file) {
		FlaggedRows flagged = flaggedRows(file);

		if (flagged.total() == 0) {
			log.info("Seed drop: no flagged rows to remove");
			return 0;
		}

		// FK-safe order: question → quiz, errand → post & quiz, occasion → post,
		// post/quiz → subject. Each service call owns its own cascade.
		for (UUID id : flagged.questionIds()) {
			productStore.removeRow(id);
		}
		for (UUID id : flagged.errandIds()) {
			errandService.delete(id);
		}
		for (UUID id : flagged.quizIds()) {
			productWrites.deleteQuizRow(id);
		}
		for (UUID id : flagged.contentIds()) {
			if (flagged.errandIds().contains(id)) {
				// The errand deletion above already removed this base post (the errand's
				// id IS its post base's id), so no separate base-post delete is needed.
				continue;
			}
			if (productStore.isOccasion(id)) {
				occasionService.deleteOccasion(id);
			}
			else {
				postService.deletePost(id);
			}
		}
		for (UUID id : flagged.subjectIds()) {
			subjectService.deleteSubject(id);
		}

		return flagged.total();
	}

	/**
	 * How many rows {@link #drop(String)} would remove for the one seeder whose
	 * {@code specs.seed.file} matches (0 when it seeded nothing) — the same match set,
	 * read without the removals. The admin's seeders card uses it for the per-seeder
	 * "seeded" state (and to gate the drop).
	 */
	public long count(String file) {
		return flaggedRows(file).total();
	}

	/**
	 * The flagged match set for a seeder: the product rows keyed by first kind (posts +
	 * occasions as the content set) plus the flagged errand base ids.
	 */
	private FlaggedRows flaggedRows(String file) {
		// The flagged product rows, keyed by first kind (the store's raw read); the
		// seed's post/occasion split is business-level, so it happens here.
		Map<String, List<UUID>> byKind = productStore.flaggedSeedProductIds(file);
		List<UUID> contentIds = new ArrayList<>(idsOf(byKind, "post"));
		contentIds.addAll(idsOf(byKind, "occasion"));
		return new FlaggedRows(idsOf(byKind, "question"), idsOf(byKind, "quiz"), contentIds, idsOf(byKind, "subject"),
				errandSource.flaggedSeedErrandIds(file));
	}

	/** The flagged match set and its size (the rows a drop removes / would remove). */
	private record FlaggedRows(List<UUID> questionIds, List<UUID> quizIds, List<UUID> contentIds, List<UUID> subjectIds,
			List<UUID> errandIds) {

		long total() {
			return questionIds.size() + quizIds.size() + contentIds.size() + subjectIds.size() + errandIds.size();
		}
	}

	private static List<UUID> idsOf(Map<String, List<UUID>> byKind, String kind) {
		List<UUID> ids = byKind.get(kind);
		return ids == null ? List.of() : ids;
	}

}
