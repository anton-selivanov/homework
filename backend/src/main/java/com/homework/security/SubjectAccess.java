package com.homework.security;

import com.homework.carrier.Role;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.service.product.ProductSource;
import com.homework.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Parent/kid visibility rules for subjects and the content filed under them (posts,
 * occasions, errands, quiz pools).
 *
 * <p>
 * A <em>parent</em> is any user with the {@code user.parent} flag (alice and bob are
 * seeded parents). Everyone else is a <em>kid</em>: parent subjects are invisible to
 * kids, and so is any content whose {@code subjectId} points at a parent subject. Content
 * without a subject is always visible. Role-based write rules (see {@code RolePolicy})
 * are orthogonal — parents still need EDITOR+ to write.
 *
 * <p>
 * ADMINs are treated like parents for subject visibility: they manage the parent flag
 * itself on the admin subjects page, so they must be able to see (and edit) parent
 * subjects.
 *
 * <p>
 * This component is the single enforcement point: content services call
 * {@link #filterVisible} on list reads, {@link #assertSubjectVisible} on by-id reads and
 * on any write that names a subject, and {@link #hasFullSubjectAccess} before allowing
 * the parent flag to be set.
 */
@Component
public class SubjectAccess {

	private final ProductSource productSource;

	public SubjectAccess(ProductSource productSource) {
		this.productSource = productSource;
	}

	/** Whether the current user carries the parent account flag. */
	public boolean isParent() {
		User user = CurrentUser.currentOrNull();
		return user != null && Boolean.TRUE.equals(user.getParent());
	}

	/**
	 * Whether the current user sees every subject: parent accounts and ADMINs (they
	 * manage the parent flag). Everyone else is restricted.
	 */
	public boolean hasFullSubjectAccess() {
		User user = CurrentUser.currentOrNull();
		return user != null && (Boolean.TRUE.equals(user.getParent()) || user.getRole() == Role.ADMIN);
	}

	/**
	 * The set of subject ids visible to the current user, or {@code null} when there is
	 * no restriction (parent/admin).
	 */
	public Set<UUID> visibleSubjectIds() {
		if (hasFullSubjectAccess()) {
			return null;
		}
		// The parent flag is the product's (specs.parent) — read through the shared
		// source.
		return productSource.subjects()
			.stream()
			.filter(s -> !Boolean.TRUE.equals(s.getParent()))
			.map(Subject::getId)
			.collect(Collectors.toSet());
	}

	/**
	 * Keeps only the items visible to the current user: items without a subject always
	 * pass; items with a subject pass when that subject is not a parent subject (or when
	 * the user has full subject access).
	 */
	public <T> List<T> filterVisible(List<T> items, Function<T, UUID> subjectIdOf) {
		Set<UUID> visible = visibleSubjectIds();
		if (visible == null) {
			return items;
		}
		return items.stream().filter(item -> {
			UUID subjectId = subjectIdOf.apply(item);
			return subjectId == null || visible.contains(subjectId);
		}).toList();
	}

	/**
	 * Asserts the current user may touch the subject — a no-op for a {@code null} subject
	 * id or for users with full subject access.
	 * @throws ResourceNotFoundException if the subject does not exist.
	 * @throws AccessDeniedException if a kid touches a parent subject (403).
	 */
	public void assertSubjectVisible(UUID subjectId) {
		if (subjectId == null || hasFullSubjectAccess()) {
			return;
		}
		// subjectById carries the 404 contract; the parent flag is the product's.
		Subject subject = productSource.subjectById(subjectId);
		if (Boolean.TRUE.equals(subject.getParent())) {
			throw new AccessDeniedException("Access to parent subject denied: " + subjectId);
		}
	}

}
