package com.homework.service.errand;

import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.security.SubjectAccess;
import com.homework.service.assignment.ErrandSource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Shared errand lookups used by every errand service: load an errand (404 if missing),
 * enforce the parent/kid visibility policy, and — where a specific errand kind is
 * required — validate the kind (400 otherwise). Keeping these in one place stops the
 * CRUD, task, quiz and habit services from each re-implementing the same guards.
 */
@Component
public class ErrandLookup {

	private final ErrandSource source;

	private final SubjectAccess subjectAccess;

	public ErrandLookup(ErrandSource source, SubjectAccess subjectAccess) {
		this.source = source;
		this.subjectAccess = subjectAccess;
	}

	/** Loads an errand, 404 if absent, enforcing the acting user's visibility scope. */
	public Errand require(UUID id) {
		Errand errand = source.byId(id);
		if (errand == null) {
			throw new ResourceNotFoundException("Errand not found with id: " + id);
		}
		subjectAccess.assertSubjectVisible(errand.getSubjectId());
		return errand;
	}

	/**
	 * {@link #require(Long)} plus a kind check — 400 if the errand is not of
	 * {@code kind}.
	 */
	public Errand requireKind(UUID id, ErrandKind kind) {
		Errand errand = require(id);
		if (errand.getKind() != kind) {
			throw new BadRequestException("Errand " + id + " is " + errand.getKind() + ", expected " + kind);
		}
		return errand;
	}

	/** Restricts a list of errands to the acting user's visible subjects. */
	public List<Errand> filterVisible(List<Errand> errands) {
		return subjectAccess.filterVisible(errands, Errand::getSubjectId);
	}

	/**
	 * No-op for a null subject; otherwise 404s if the subject is outside the user's
	 * scope.
	 */
	public void assertVisibleSubjectId(UUID subjectId) {
		if (subjectId != null) {
			subjectAccess.assertSubjectVisible(subjectId);
		}
	}

}
