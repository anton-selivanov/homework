package com.homework.service.assignment;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lookups over the ticket's native {@code references.base} link — the stable relation
 * between an errand's post base product (its id, the wire contract's id) and the
 * {@code UUID} assignment id of the 5-table model ({@code docs/DATA_MODEL.md} §4.3).
 * Batch variants keep the read pipelines at one query instead of one per row.
 */
@Component
public class AssignmentIds {

	private final JdbcTemplate jdbcTemplate;

	public AssignmentIds(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * The base product id a given assignment's ticket points at — its own
	 * {@code references.base} link (the base product's id); {@code null} for a
	 * {@code null} assignment id or one whose {@code references.base} is absent.
	 */
	public UUID baseProductId(UUID assignmentId) {
		if (assignmentId == null) {
			return null;
		}
		List<String> bases = jdbcTemplate.query("SELECT a.references #>> '{base,0}' FROM assignment a WHERE a.id = ?",
				(rs, n) -> rs.getString(1), assignmentId);
		String base = bases.isEmpty() ? null : bases.get(0);
		return base == null || base.isBlank() ? null : UUID.fromString(base);
	}

	/**
	 * The assignment id whose ticket points at the given base product — its native
	 * {@code references.base} link matched directly; {@code null} for a {@code null} id
	 * or one that is not a ticket's base (the inverse of {@link #baseProductId} — the
	 * detail read, where the route carries the base product id).
	 */
	public UUID assignmentIdFor(UUID baseProductId) {
		if (baseProductId == null) {
			return null;
		}
		List<UUID> ids = jdbcTemplate.query("SELECT a.id FROM assignment a WHERE a.references #>> '{base,0}' = ?",
				(rs, n) -> rs.getObject("id", UUID.class), baseProductId.toString());
		return ids.isEmpty() ? null : ids.get(0);
	}

	/**
	 * Batch reverse lookup: the given assignment ids → their base product ids (ids whose
	 * {@code references.base} is absent are simply absent from the result). One query, no
	 * N+1.
	 */
	public Map<UUID, UUID> baseProductIds(Collection<UUID> assignmentIds) {
		Set<UUID> ids = new LinkedHashSet<>(assignmentIds);
		ids.remove(null);
		if (ids.isEmpty()) {
			return Map.of();
		}
		List<Object[]> rows = jdbcTemplate.query(
				"SELECT a.id, a.references #>> '{base,0}' AS base FROM assignment a" + " WHERE a.id IN ("
						+ String.join(",", Collections.nCopies(ids.size(), "?")) + ")",
				(rs, n) -> new Object[] { rs.getObject("id", UUID.class), rs.getString("base") }, ids.toArray());
		Map<UUID, UUID> out = new HashMap<>();
		for (Object[] row : rows) {
			String base = (String) row[1];
			if (base != null && !base.isBlank()) {
				out.put((UUID) row[0], UUID.fromString(base));
			}
		}
		return out;
	}

	/**
	 * Batch forward lookup: the given base product ids → their assignment ids (ids that
	 * are not a ticket's base are absent from the result). One query, no N+1.
	 */
	public Map<UUID, UUID> assignmentsFor(Collection<UUID> baseProductIds) {
		Set<UUID> ids = new LinkedHashSet<>(baseProductIds);
		ids.remove(null);
		if (ids.isEmpty()) {
			return Map.of();
		}
		List<Object[]> rows = jdbcTemplate.query(
				"SELECT a.id, a.references #>> '{base,0}' AS base FROM assignment a"
						+ " WHERE a.references #>> '{base,0}' IN ("
						+ String.join(",", Collections.nCopies(ids.size(), "?")) + ")",
				(rs, n) -> new Object[] { rs.getObject("id", UUID.class), rs.getString("base") },
				ids.stream().map(UUID::toString).toArray());
		Map<UUID, UUID> out = new HashMap<>();
		for (Object[] row : rows) {
			String base = (String) row[1];
			if (base != null && !base.isBlank()) {
				out.put(UUID.fromString(base), (UUID) row[0]);
			}
		}
		return out;
	}

}
