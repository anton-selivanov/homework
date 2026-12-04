package com.homework.repository;

import com.homework.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Spring Data repository for {@link Assignment} rows (the 5-table model's ticket table,
 * see {@code docs/DATA_MODEL.md} §4.3).
 */
public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

	/** Every assignment, newest first. */
	List<Assignment> findAllByOrderByCreatedDesc();

	/** The assignments currently held by a person (the one typed edge), newest first. */
	List<Assignment> findByAssigneeOrderByCreatedDesc(Long assignee);

	/**
	 * Assignments whose {@code kinds} list contains the given kind id (JSONB containment:
	 * {@code kinds @> '"habit"'}), newest first. {@code kind} must already be the JSON
	 * document (the quoted kind id) — the service validates it against the product-kinds
	 * registry first.
	 */
	@Transactional
	@Query(value = "SELECT * FROM assignment WHERE kinds @> CAST(:kind AS jsonb) ORDER BY created DESC",
			nativeQuery = true)
	List<Assignment> findByKindContaining(@Param("kind") String kind);

	/**
	 * The assignments whose {@code perf_due} (the step 4.2 generated column, extracted
	 * from {@code specs.due}) falls in the closed interval {@code [from, to]} — the
	 * "what's due this week" hot range query, served by the {@code perf_assignment_due}
	 * b-tree. The data stays in {@code specs} (D7); this query never touches it by hand.
	 */
	@Transactional
	@Query(value = "SELECT * FROM assignment WHERE perf_due BETWEEN ?1 AND ?2 ORDER BY perf_due", nativeQuery = true)
	List<Assignment> findDueBetween(Instant from, Instant to);

}
