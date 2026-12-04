package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The product→media edge: {@code product."references"->media} holds the {@code media} ids
 * of the files a product uses — the reference points <em>product→media</em> (D27), never
 * the reverse, so one media row may serve several products (M2M) and a media row / file
 * survives as long as any product still references it.
 *
 * <p>
 * The write-path owner of the media section: this is where the edge is added and removed
 * (upload / delete, see {@code PostMediaService}), and where the read surfaces resolve a
 * post's files ({@code PostMediaService} and {@code PostEnricher}). The product store
 * deliberately <em>preserves</em> the existing {@code "references"} on re-upsert, so the
 * two never fight over the section.
 *
 * <p>
 * Reads are tolerant (D22): a missing or malformed section degrades to empty instead of
 * failing the request. Media ids are stored as JSON numbers (the media ids).
 */
@Component
public class ProductMedia {

	private static final Logger log = LoggerFactory.getLogger(ProductMedia.class);

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	public ProductMedia(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	/**
	 * The media ids of the given post's product, in reference (upload) order — empty when
	 * the post has no product row yet, no media, or an unreadable section.
	 */
	public List<Long> mediaFor(UUID productId) {
		UUID product = productId;
		if (product == null) {
			return List.of();
		}
		try {
			return jdbcTemplate.query(
					"SELECT x.id FROM product p" + " CROSS JOIN LATERAL jsonb_array_elements"
							+ "(COALESCE(p.\"references\"->'media', '[]'::jsonb)) AS x(id)" + " WHERE p.id = ?",
					(rs, n) -> {
						try {
							return rs.getLong("id");
						}
						catch (SQLException e) {
							return null; // a non-numeric entry — tolerated read, skipped
						}
					}, product);
		}
		catch (RuntimeException e) {
			log.debug("Product {}: media section unreadable; treating as empty", product, e);
			return List.of();
		}
	}

	/**
	 * Batch form of {@link #mediaFor}: the given post ids → their media ids in reference
	 * order (posts without a product row or without media are simply absent). One query,
	 * no N+1.
	 */
	public Map<UUID, List<Long>> mediaForBatch(Collection<UUID> productIds) {
		Set<UUID> products = new LinkedHashSet<>(productIds);
		products.remove(null);
		if (products.isEmpty()) {
			return Map.of();
		}
		List<Object> args = new ArrayList<>(products);
		List<Object[]> rows;
		try {
			rows = jdbcTemplate.query(
					"SELECT p.id AS product, x.id AS media" + " FROM product p"
							+ " CROSS JOIN LATERAL jsonb_array_elements"
							+ "(COALESCE(p.\"references\"->'media', '[]'::jsonb)) AS x(id)" + " WHERE p.id IN ("
							+ ProductReads.inClause(products.size()) + ")",
					(rs, n) -> new Object[] { rs.getObject("product", UUID.class), parseLongOrNull(rs) },
					args.toArray());
		}
		catch (RuntimeException e) {
			log.debug("Batch media lookup failed; treating all as media-less", e);
			return Map.of();
		}
		Map<UUID, List<Long>> out = new HashMap<>();
		for (Object[] row : rows) {
			if (row[1] instanceof Long mediaId) {
				out.computeIfAbsent((UUID) row[0], k -> new ArrayList<>()).add(mediaId);
			}
		}
		return out;
	}

	/**
	 * Adds the media id to the post's product media list (a duplicate is a no-op). The
	 * product row must exist — the caller ensures it (see
	 * {@code ProductWrites#ensureRow}) — so the media never dangles without an owner.
	 */
	public void addMedia(UUID productId, long mediaId) {
		UUID product = productId;
		if (product == null) {
			throw new IllegalStateException(
					"Post " + productId + " has no product row yet; ensure it before adding media");
		}
		List<Long> current = mediaFor(productId);
		if (current.contains(mediaId)) {
			return;
		}
		List<Long> next = new ArrayList<>(current);
		next.add(mediaId);
		writeMedia(product, next);
	}

	/** Removes the media id from the post's product media list (a no-op when absent). */
	public void removeMedia(UUID productId, long mediaId) {
		UUID product = productId;
		if (product == null) {
			return;
		}
		List<Long> current = mediaFor(productId);
		if (!current.contains(mediaId)) {
			return;
		}
		List<Long> next = current.stream().filter(id -> !id.equals(mediaId)).toList();
		writeMedia(product, next);
	}

	/**
	 * The M2M guard: whether any product <em>other than</em> {@code excludeProduct} (or
	 * any product at all, when it is {@code null}) still references the media id — i.e.
	 * whether the media row / file may not be deleted yet.
	 */
	public boolean referencedElsewhere(long mediaId, UUID excludeProduct) {
		Long count;
		if (excludeProduct == null) {
			count = jdbcTemplate.queryForObject(
					"SELECT count(*) FROM product WHERE \"references\"->'media' @> to_jsonb(?)", Long.class,
					String.valueOf(mediaId));
		}
		else {
			count = jdbcTemplate.queryForObject(
					"SELECT count(*) FROM product WHERE \"references\"->'media' @> to_jsonb(?) AND id <> ?", Long.class,
					String.valueOf(mediaId), excludeProduct);
		}
		return count != null && count > 0;
	}

	// ------------------------------------------------------------------
	// Plumbing
	// ------------------------------------------------------------------

	/** Writes the media list into the product's {@code "references"->media}. */
	private void writeMedia(UUID product, List<Long> mediaIds) {
		jdbcTemplate
			.update("UPDATE product SET \"references\" = jsonb_set(COALESCE(\"references\", '{}'::jsonb), '{media}',"
					+ " ?::jsonb) WHERE id = ?", Json.serialize(objectMapper, mediaIds), product);
	}

	/** A numeric media id, tolerating non-numeric entries (tolerant read). */
	private static Long parseLongOrNull(ResultSet rs) throws SQLException {
		String id = rs.getString("media");
		if (id == null) {
			return null;
		}
		try {
			return Long.parseLong(id);
		}
		catch (NumberFormatException e) {
			return null;
		}
	}

}
