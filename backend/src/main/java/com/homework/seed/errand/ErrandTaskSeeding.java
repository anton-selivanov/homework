package com.homework.seed.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import java.util.UUID;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.errand.TaskState;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.TaskStateRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.homework.seed.SeedData.ProofSeed;
import com.homework.seed.SeedData.TaskSeed;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Seeds the ordered checklist of a SIMPLE errand: one {@code ["task"]} product row per
 * item (order, text, weight) at write time — the legacy {@code task} table is gone
 * (refactor plan 6.1, slice 13) — plus the checklist's initial state as one append-only
 * {@code state} record carrying each task's initial done flag (the record model's state;
 * the task rows no longer hold the done flag).
 *
 * <p>
 * Split out of the former {@code ErrandSeeder} so each errand kind's seed logic (SIMPLE
 * tasks, HABIT streak, QUIZ pool) is an independent, testable unit — mirroring how the
 * runtime service layer separates them. Invoked by {@link com.homework.seed.ErrandSeeder}
 * once the errand row exists.
 */
@Component
public class ErrandTaskSeeding {

	private static final Logger log = LoggerFactory.getLogger(ErrandTaskSeeding.class);

	/**
	 * The checklist write (refactor plan 6.1, slice 13): the seed persists the
	 * {@code ["task"]} product rows at seed time (the legacy {@code task} table is
	 * dropped, so the post-seed mirror no longer has rows to read).
	 */
	private final ProductWrites productWrites;

	private final ObjectMapper objectMapper;

	private final TaskStateRecorder taskStateRecorder;

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	public ErrandTaskSeeding(ProductWrites productWrites, ObjectMapper objectMapper,
			TaskStateRecorder taskStateRecorder, PersonRepository personRepository, PersonUserMapper mapper) {
		this.productWrites = productWrites;
		this.objectMapper = objectMapper;
		this.taskStateRecorder = taskStateRecorder;
		this.personRepository = personRepository;
		this.mapper = mapper;
	}

	/**
	 * Creates one {@code ["task"]} product row per seed task (ordered from 1) and records
	 * each task's initial done flag (and optional proof) as one append-only {@code state}
	 * record (a no-op when there are no tasks).
	 */
	public void seed(Errand errand, List<TaskSeed> tasks) {
		if (tasks == null || tasks.isEmpty()) {
			return;
		}
		UUID errandId = errand.getId();
		List<ErrandTask> rows = new ArrayList<>();
		int order = 1;
		for (TaskSeed task : tasks) {
			// The task's Long id used to come from the (now dropped) task table's
			// IDENTITY;
			// the drop migrator's sequence is the source (refactor plan 6.1, slice 13).
			ErrandTask row = new ErrandTask();
			row.setId(productWrites.nextTaskId());
			row.setErrandId(errandId);
			row.setOrderNumber(order++);
			row.setText(task.text());
			row.setWeight(1);
			productWrites.writeTask(row, errand);
			rows.add(row);
		}
		// Record each task's initial state — done flag + optional proof — in the
		// checklist's state (one `state` record). A task's proof is a hand-written
		// evidence post seeded here and linked from its state row.
		List<TaskState> states = new ArrayList<>();
		for (int i = 0; i < rows.size(); i++) {
			states.add(new TaskState(rows.get(i).getId(), tasks.get(i).done(),
					createProofPost(errand, tasks.get(i).proof())));
		}
		taskStateRecorder.recordTaskState(errandId, null, TaskState.write(states, objectMapper));
	}

	/**
	 * Seeds a task's proof — the hand-written evidence post (a plain post authored by the
	 * doer) — and returns its id for the task's state row (null when the task carries no
	 * proof, or its author is unresolvable).
	 */
	private UUID createProofPost(Errand errand, ProofSeed proof) {
		if (proof == null) {
			return null;
		}
		User author = personRepository.findByLogin(proof.authorUsername()).map(mapper::toUser).orElse(null);
		if (author == null) {
			log.warn("Proof '{}' author '{}' not found - no proof linked", proof.title(), proof.authorUsername());
			return null;
		}
		Post post = new Post();
		post.setId(productWrites.nextPostId());
		post.setTitle(proof.title());
		post.setContent(proof.body());
		post.setAuthorId(author.getId());
		post.setSubjectId(errand.getSubjectId());
		Instant now = Instant.now();
		post.setCreatedAt(now);
		post.setUpdatedAt(now);
		productWrites.writePost(post);
		log.info("Created task proof '{}' (id={}) for errand '{}'", proof.title(), post.getId(), errand.getTitle());
		return post.getId();
	}

}
