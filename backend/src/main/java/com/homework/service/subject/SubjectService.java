package com.homework.service.subject;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;

import com.homework.dto.subject.SubjectCreateRequest;
import com.homework.dto.subject.SubjectResponse;
import com.homework.dto.subject.SubjectUpdateRequest;
import com.homework.carrier.Subject;
import com.homework.mapper.SubjectMapper;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.util.PartialUpdate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.Map;

/**
 * Service class for managing study subjects (CRUD + name search). Like the other content
 * services, every mutation is audited (see {@code backend/ARCHITECTURE.md}, "Audit
 * Logging").
 */
@Service
public class SubjectService {

	private final SubjectMapper subjectMapper;

	private final AuditService auditService;

	private final SubjectAccess subjectAccess;

	/**
	 * The read source: the reads below fetch their rows (and post counts) from the
	 * {@code product} table.
	 */
	private final ProductSource productSource;

	/**
	 * The write-time product persistence: the create, update and delete below write the
	 * {@code ["subject"]} product row in the caller's transaction, so the reads see it
	 * immediately.
	 */
	private final ProductWrites productWrites;

	public SubjectService(SubjectMapper subjectMapper, AuditService auditService, SubjectAccess subjectAccess,
			ProductSource productSource, ProductWrites productWrites) {
		this.subjectMapper = subjectMapper;
		this.auditService = auditService;
		this.subjectAccess = subjectAccess;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	/**
	 * Returns all subjects visible to the current user (parent subjects are hidden from
	 * kids).
	 */
	@Transactional(readOnly = true)
	public List<SubjectResponse> getAllSubjects() {
		Map<UUID, Long> counts = productSource.postCountsBySubject();
		return subjectAccess.filterVisible(productSource.subjects(), Subject::getId)
			.stream()
			.map(s -> subjectMapper.toResponse(s, counts.getOrDefault(s.getId(), 0L).intValue()))
			.toList();
	}

	/**
	 * Returns a subject by ID.
	 * @throws ResourceNotFoundException if the subject does not exist.
	 * @throws AccessDeniedException if a kid requests a parent subject (403).
	 */
	@Transactional(readOnly = true)
	public SubjectResponse getSubjectById(UUID id) {
		// subjectById carries the 404 contract (a missing row is a 404).
		Subject subject = productSource.subjectById(id);
		subjectAccess.assertSubjectVisible(id);
		return subjectMapper.toResponse(subject, (int) productSource.postCountForSubject(id));
	}

	/** Case-insensitive search on the subjects visible to the current user. */
	@Transactional(readOnly = true)
	public List<SubjectResponse> searchSubjects(String name) {
		Map<UUID, Long> counts = productSource.postCountsBySubject();
		return subjectAccess.filterVisible(productSource.subjectsNamed(name), Subject::getId)
			.stream()
			.map(s -> subjectMapper.toResponse(s, counts.getOrDefault(s.getId(), 0L).intValue()))
			.toList();
	}

	/**
	 * Creates a new study subject. Name and color are required and validated on the
	 * request DTO.
	 * @throws AccessDeniedException if a non-parent, non-admin user tries to create a
	 * subject marked as parent.
	 */
	@Transactional
	public SubjectResponse createSubject(SubjectCreateRequest request) {
		requireMaySetParentFlag(Boolean.TRUE.equals(request.parent()));
		// The subject is product-primary: the UUID id is a fresh UUID and the row is
		// written straight to product in this transaction.
		UUID id = productWrites.nextSubjectId();
		Subject subject = subjectMapper.toEntity(request);
		subject.setId(id);
		if (subject.getParent() == null) {
			subject.setParent(false);
		}
		productWrites.writeSubject(subject);
		auditService.log(AuditAction.SUBJECT_CREATE,
				"Subject created: id=" + id + " name=\"" + subject.getName() + "\" parent=" + subject.getParent());
		return subjectMapper.toResponse(subject, 0);
	}

	/**
	 * Updates an existing subject. A {@code null} field is left unchanged; a non-null
	 * value overwrites it (a blank value for a required field is ignored — see
	 * {@link com.homework.util.PartialUpdate}).
	 * @throws ResourceNotFoundException if the subject does not exist.
	 */
	@Transactional
	public SubjectResponse updateSubject(UUID id, SubjectUpdateRequest request) {
		// subjectById carries the 404 contract (a missing row is a 404).
		Subject subject = productSource.subjectById(id);
		subjectAccess.assertSubjectVisible(id);
		requireMaySetParentFlag(Boolean.TRUE.equals(request.parent()));

		PartialUpdate.required(request.name(), subject::setName);
		PartialUpdate.present(request.description(), subject::setDescription);
		PartialUpdate.required(request.color(), subject::setColor);
		PartialUpdate.present(request.orderNumber(), subject::setOrderNumber);
		PartialUpdate.present(request.parent(), subject::setParent);

		productWrites.writeSubject(subject);
		auditService.log(AuditAction.SUBJECT_UPDATE,
				"Subject updated: id=" + id + " name=\"" + subject.getName() + "\"");
		// The post count comes from the same read source the list does.
		return subjectMapper.toResponse(subject, (int) productSource.postCountForSubject(id));
	}

	/**
	 * Deletes a subject.
	 * @throws ResourceNotFoundException if the subject does not exist.
	 */
	@Transactional
	public void deleteSubject(UUID id) {
		// subjectById carries the 404 contract (a missing row is a 404).
		Subject existing = productSource.subjectById(id);
		subjectAccess.assertSubjectVisible(id);
		productWrites.deleteSubjectRow(id);
		auditService.log(AuditAction.SUBJECT_DELETE,
				"Subject deleted: id=" + id + " name=\"" + existing.getName() + "\"");
	}

	/**
	 * Only parents / ADMINs may mark a subject as parent (that flag gates what kids can
	 * see), so setting it requires full subject access.
	 */
	private void requireMaySetParentFlag(boolean wantsParent) {
		if (wantsParent && !subjectAccess.hasFullSubjectAccess()) {
			throw new AccessDeniedException("Only parents may mark a subject as parent");
		}
	}

}
