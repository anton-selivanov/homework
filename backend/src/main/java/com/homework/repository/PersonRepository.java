package com.homework.repository;

import com.homework.entity.Person;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Spring Data repository for {@link Person} rows (the 5-table model's actor table, see
 * {@code docs/DATA_MODEL.md} §4.1).
 */
public interface PersonRepository extends JpaRepository<Person, Long> {

	/** Lookup by the unique login handle stored in {@code name->>'login'}. */
	@Query(value = "SELECT * FROM person WHERE name->>'login' = :login", nativeQuery = true)
	Optional<Person> findByLogin(@Param("login") String login);

	/** Whether a person with this login already exists. */
	@Query(value = "SELECT EXISTS(SELECT 1 FROM person WHERE name->>'login' = :login)", nativeQuery = true)
	boolean existsByLogin(@Param("login") String login);

	/** Whether a person carries this email in its {@code contacts} section. */
	@Query(value = "SELECT EXISTS(SELECT 1 FROM person WHERE contacts->>'email' = :email)", nativeQuery = true)
	boolean existsByEmail(@Param("email") String email);

	/** Whether any person other than the given id carries this email. */
	@Query(value = "SELECT EXISTS(SELECT 1 FROM person WHERE contacts->>'email' = :email AND id <> :id)",
			nativeQuery = true)
	boolean existsByEmailAndIdNot(@Param("email") String email, @Param("id") Long id);

}
