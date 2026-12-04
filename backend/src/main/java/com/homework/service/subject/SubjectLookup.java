package com.homework.service.subject;

import com.homework.carrier.Subject;
import com.homework.exception.BadRequestException;
import com.homework.service.product.ProductSource;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Shared subject-resolution guards used by every content service (post, pool, occasion,
 * errand) so each does not re-implement the "look the subject up and throw the right
 * error" logic.
 *
 * <p>
 * Subjects are mandatory on the create paths ({@link #require}) and
 * optional-but-validated on the update paths ({@link #requireIfPresent}). Parent/kid
 * <i>visibility</i> stays with {@code SubjectAccess} — this class only owns existence
 * (and presence) checks.
 *
 * <p>
 * Also provides the shared {@link #namesFor} batch lookup so enrichment paths do not each
 * re-implement the "load a batch of subjects and project to a name map" pattern.
 */
@Component
public class SubjectLookup {

	private final ProductSource productSource;

	public SubjectLookup(ProductSource productSource) {
		this.productSource = productSource;
	}

	/**
	 * Resolves {@code subjectId} to its {@link Subject}, requiring it to be present and
	 * to exist (used on create paths where a subject is mandatory).
	 * @throws BadRequestException if {@code subjectId} is {@code null}
	 * @throws ResourceNotFoundException if the subject does not exist
	 */
	public Subject require(UUID subjectId) {
		if (subjectId == null) {
			throw new BadRequestException("A subject is required");
		}
		return requireExisting(subjectId);
	}

	/**
	 * Resolves {@code subjectId} to its {@link Subject} when one is supplied; returns
	 * {@code null} (meaning "no change") when it is (used on update paths where the
	 * subject is optional).
	 * @throws ResourceNotFoundException if a non-null id does not exist
	 */
	public Subject requireIfPresent(UUID subjectId) {
		if (subjectId == null) {
			return null;
		}
		return requireExisting(subjectId);
	}

	/**
	 * Loads a map of the given subject ids to their display names (ids not found are
	 * omitted). Returns an empty map when no valid ids are given.
	 */
	public Map<UUID, String> namesFor(List<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return Map.of();
		}
		List<UUID> valid = ids.stream().filter(Objects::nonNull).toList();
		if (valid.isEmpty()) {
			return Map.of();
		}
		Map<UUID, String> names = new HashMap<>();
		for (Subject subject : productSource.subjects()) {
			if (subject.getId() != null && valid.contains(subject.getId()) && subject.getName() != null) {
				names.put(subject.getId(), subject.getName());
			}
		}
		return names;
	}

	private Subject requireExisting(UUID subjectId) {
		// subjectById carries the 404 contract.
		return productSource.subjectById(subjectId);
	}

}
