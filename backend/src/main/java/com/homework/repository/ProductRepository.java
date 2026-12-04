package com.homework.repository;

import com.homework.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Spring Data repository for {@link Product} rows (the 5-table model's creation table,
 * see {@code docs/DATA_MODEL.md} §4.2).
 */
public interface ProductRepository extends JpaRepository<Product, UUID> {

	/** Batch fetch by id. */
	List<Product> findByIdIn(List<UUID> ids);

	/** Every product, newest first. */
	List<Product> findAllByOrderByCreatedDesc();

	/**
	 * Products whose {@code kinds} list contains the given kind id (JSONB containment:
	 * {@code kinds @> '["question"]'}), newest first. {@code kind} must already be the
	 * single-element JSON array {@code ["question"]} — the service validates it against
	 * the product-kinds registry first.
	 */
	@Transactional
	@Query(value = "SELECT * FROM product WHERE kinds @> CAST(:kind AS jsonb) ORDER BY created DESC",
			nativeQuery = true)
	List<Product> findByKindContaining(@Param("kind") String kind);

	/**
	 * Products whose {@code kinds} list contains the given kind id <b>and</b> whose
	 * {@code subjects} list contains the given subject product id (JSONB containment on
	 * both — the "everything under subject X" curriculum query, served by the
	 * {@code perf_product_by_subject} GIN index). Both parameters must already be JSON
	 * documents (the {@code ["kind"]} array; the {@code [uuid]} list).
	 */
	@Transactional
	@Query(value = "SELECT * FROM product WHERE kinds @> CAST(:kind AS jsonb)"
			+ " AND subjects @> CAST(:subject AS jsonb) ORDER BY created DESC", nativeQuery = true)
	List<Product> findByKindContainingAndSubjectContaining(@Param("kind") String kind,
			@Param("subject") String subject);

}
