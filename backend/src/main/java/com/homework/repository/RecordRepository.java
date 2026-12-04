package com.homework.repository;

import com.homework.entity.Record;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Spring Data repository for {@link Record} rows (the 5-table model's autofact table, see
 * {@code docs/DATA_MODEL.md} §4.4). Append-only: read + insert only — there is
 * deliberately no update path (P6).
 */
public interface RecordRepository extends JpaRepository<Record, UUID> {

	/** Every record, most recent first. */
	List<Record> findAllByOrderByOccurredDesc();

	/** The records a person acted on (the one typed edge), most recent first. */
	List<Record> findByActorOrderByOccurredDesc(Long actor);

	/** The records of a given fact name (e.g. {@code score}), most recent first. */
	List<Record> findByEventOrderByOccurredDesc(String event);

}
