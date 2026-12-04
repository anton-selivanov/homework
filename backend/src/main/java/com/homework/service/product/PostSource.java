package com.homework.service.product;

import com.homework.carrier.Post;
import com.homework.entity.Product;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The read of the {@code post} surface from the {@code product} table: the plain posts
 * (kinds {@code ["post"]}, errand base rows excluded) and the un-scoped content base
 * rows, restored to the wire-shaped {@link Post} carriers so the enrichment pipelines,
 * visibility rules, mappers and the wire contract are unchanged. Tolerant by design
 * (D22).
 */
@Component
public class PostSource {

	private final ProductRepository productRepository;

	private final ProductReads reads;

	private final JdbcTemplate jdbcTemplate;

	public PostSource(ProductRepository productRepository, ProductReads reads, JdbcTemplate jdbcTemplate) {
		this.productRepository = productRepository;
		this.reads = reads;
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * All plain posts (kinds {@code ["post"]}, errand base rows excluded) newest first,
	 * as wire-shaped {@link Post} entities.
	 */
	public List<Post> plainPosts() {
		return materializePosts(productRepository.findByKindContaining(reads.kindJson("post")));
	}

	/**
	 * The plain posts filed under the given subject, natural order (id ascending). Empty
	 * when the subject is unknown. The subject's product id is its own id and the fetch
	 * is the {@code kinds @> 'post' AND subjects @> '[id]'} containment query (served by
	 * the {@code perf_product_by_subject} GIN index) instead of loading every post and
	 * filtering in memory.
	 */
	public List<Post> plainPostsBySubject(UUID subjectId) {
		if (subjectId == null) {
			return List.of();
		}
		List<Product> products = productRepository.findByKindContainingAndSubjectContaining(reads.kindJson("post"),
				reads.subjectProductJson(subjectId));
		List<Post> posts = materializePosts(products);
		return posts.stream()
			.filter(p -> subjectId.equals(p.getSubjectId()))
			.sorted(Comparator.comparing(Post::getId, Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
	}

	/**
	 * A single plain post (a missing id, or one that is an occasion/errand base row, is a
	 * 404 — the plain-post scoping contract).
	 */
	public Post plainPostById(UUID id) {
		List<Post> found = plainPostsByIds(List.of(id));
		if (found.isEmpty()) {
			throw new ResourceNotFoundException("Post not found with id: " + id);
		}
		return found.get(0);
	}

	/**
	 * The given plain posts by product id (ids that are missing, or not plain posts, are
	 * dropped silently — the batched-read contract).
	 */
	public List<Post> plainPostsByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		List<Product> products = productRepository.findByIdIn(new ArrayList<>(ids));
		products = products.stream()
			.filter(p -> reads.containsText(p.getKinds(), "post") && !reads.containsText(p.getKinds(), "occasion"))
			.toList();
		return materializePosts(products);
	}

	/**
	 * A single content base row by id (a plain post, an occasion, or an errand base —
	 * whichever carries the id), the un-scoped read the media path and the errand
	 * base-row read need.
	 * @throws ResourceNotFoundException when no base row carries the id.
	 */
	public Post baseRowById(UUID id) {
		List<Post> found = baseRowByIds(List.of(id));
		if (found.isEmpty()) {
			throw new ResourceNotFoundException("Post not found with id: " + id);
		}
		return found.get(0);
	}

	/**
	 * The given base rows by product id (ids that are missing are dropped silently — the
	 * batched-read contract), un-scoped: a plain post, an occasion, or an errand base.
	 */
	public List<Post> baseRowByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		return materializeBase(productRepository.findByIdIn(new ArrayList<>(ids)));
	}

	/**
	 * The given product rows by id, as raw 5-table entities (unmaterialized — a read
	 * surface that maps its own wire shape fetches through here instead of the repository
	 * directly); ids that are missing are dropped silently — the batched-read contract.
	 */
	public List<Product> rawByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		List<Product> rows = productRepository.findByIdIn(new ArrayList<>(ids));
		return rows == null ? List.of() : rows;
	}

	/**
	 * The given post ids that are errand base rows (an errand's post base — the
	 * plain-post surface's exclusion): a base row is an errand iff its ticket carries it
	 * in {@code references.base}.
	 */
	public Set<UUID> errandBaseIds(Collection<UUID> productIds) {
		if (productIds == null || productIds.isEmpty()) {
			return Set.of();
		}
		Set<UUID> ids = new LinkedHashSet<>(productIds);
		ids.remove(null);
		if (ids.isEmpty()) {
			return Set.of();
		}
		// A stable bind order for the IN-clause arguments.
		List<UUID> sorted = ids.stream().sorted(Comparator.comparing(UUID::toString)).toList();
		List<UUID> bases = jdbcTemplate
			.query("SELECT p.id FROM product p WHERE p.id IN (" + ProductReads.inClause(sorted.size())
					+ ") AND EXISTS (SELECT 1 FROM assignment a" + " WHERE a.references #>> '{base,0}' = p.id::text)",
					(rs, n) -> rs.getObject("id", UUID.class), sorted.toArray());
		return new LinkedHashSet<>(bases);
	}

	/**
	 * Product rows (a {@code ["post"]} surface) → wire-shaped {@link Post} entities,
	 * dropping any base row that carries an errand ticket (the plain-post scoping) and
	 * keeping the repository's order.
	 */
	private List<Post> materializePosts(List<Product> products) {
		if (products == null || products.isEmpty()) {
			return List.of();
		}
		Set<UUID> errandBases = errandBaseIds(reads.productIds(products));
		List<Post> out = new ArrayList<>();
		for (Product p : products) {
			if (errandBases.contains(p.getId())) {
				continue;
			}
			out.add(baseRow(p));
		}
		return out;
	}

	/**
	 * The given base rows → wire-shaped {@link Post} carriers (no plain-post scoping —
	 * the caller decides what a row is), keeping the repository's order.
	 */
	private List<Post> materializeBase(List<Product> products) {
		if (products == null || products.isEmpty()) {
			return List.of();
		}
		List<Post> out = new ArrayList<>();
		for (Product p : products) {
			out.add(baseRow(p));
		}
		return out;
	}

	/**
	 * One {@code product} row → its wire-shaped {@link Post} carrier (id = the product id
	 * — they are the same UUID).
	 */
	private Post baseRow(Product p) {
		Post post = new Post();
		post.setId(p.getId());
		post.setTitle(p.getName());
		post.setContent(p.getBody());
		post.setAuthorId(reads.firstLong(p.getAuthors()));
		post.setSubjectId(reads.subjectProductOf(p).orElse(null));
		post.setCreatedAt(p.getCreated());
		post.setUpdatedAt(p.getUpdated());
		return post;
	}

}
