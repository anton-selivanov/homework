package com.homework.service.account;

import com.homework.dto.account.AdminUserResponse;
import com.homework.dto.account.CreateUserRequest;
import com.homework.dto.account.UpdateUserRequest;
import com.homework.dto.account.UserResponse;
import com.homework.entity.Person;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.PersonRepository;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * User account lookups and admin account management: the {@code person} row is the single
 * source of truth for every read and write here.
 *
 * <p>
 * {@link #listStaffUsers()} is the staff-only (EDITOR/ADMIN) lookup that populates the
 * errand owner/assignee pickers. The {@code listAllUsers} / {@code createUser} /
 * {@code updateUser} trio is admin-only management of any account (all roles), guarded by
 * {@code RolePolicy.ADMIN_ONLY} in the controller.
 */
@Service
public class UserService {

	private final PersonRepository personRepository;

	private final PersonWrites personWrites;

	private final PersonUserMapper personUserMapper;

	private final PasswordEncoder passwordEncoder;

	private final AuditService auditService;

	public UserService(PersonRepository personRepository, PersonWrites personWrites, PersonUserMapper personUserMapper,
			PasswordEncoder passwordEncoder, AuditService auditService) {
		this.personRepository = personRepository;
		this.personWrites = personWrites;
		this.personUserMapper = personUserMapper;
		this.passwordEncoder = passwordEncoder;
		this.auditService = auditService;
	}

	/**
	 * @return all staff (EDITOR/ADMIN) users, ordered by id.
	 */
	@Transactional(readOnly = true)
	public List<UserResponse> listStaffUsers() {
		return personRepository.findAll()
			.stream()
			.map(personUserMapper::toUser)
			.filter(Objects::nonNull)
			.filter(u -> u.getRole() == Role.EDITOR || u.getRole() == Role.ADMIN)
			.sorted(Comparator.comparing(User::getId))
			.map(u -> new UserResponse(u.getId(), u.getUsername(), u.getNickname(), u.getRole()))
			.toList();
	}

	/**
	 * @return every account (all roles), ordered by id — the admin user-management list.
	 */
	@Transactional(readOnly = true)
	public List<AdminUserResponse> listAllUsers() {
		return personRepository.findAll()
			.stream()
			.map(personUserMapper::toUser)
			.filter(Objects::nonNull)
			.sorted(Comparator.comparing(User::getId))
			.map(UserService::toAdminResponse)
			.toList();
	}

	/**
	 * Creates a new account. Defaults (when a field is absent) are READER / active /
	 * non-parent. The {@code person} row is written (its identity id becomes the account
	 * id) — the single account write.
	 * @throws BadRequestException if the username or email is already taken.
	 */
	@Transactional
	public AdminUserResponse createUser(CreateUserRequest request) {
		String username = request.username().trim();
		String email = request.email().trim();

		if (personRepository.existsByLogin(username)) {
			throw new BadRequestException("A user with this username already exists");
		}
		if (personRepository.existsByEmail(email)) {
			throw new BadRequestException("A user with this email already exists");
		}

		User account = new User();
		account.setUsername(username);
		account.setNickname(normalizeNickname(request.nickname()));
		account.setEmail(email);
		account.setRole(request.role() != null ? request.role() : Role.READER);
		account.setActive(request.active() != null ? request.active() : Boolean.TRUE);
		account.setParent(request.parent() != null ? request.parent() : Boolean.FALSE);
		account.setPassword(passwordEncoder.encode(request.password()));
		Person saved = personWrites.createAccount(account);
		account.setId(saved.getId());

		auditService.log(account, AuditAction.USER_CREATE, "Admin created user: " + username + " role="
				+ account.getRole() + " active=" + account.getActive() + " parent=" + account.getParent());
		return toAdminResponse(account);
	}

	/**
	 * Partially updates an existing account: only the non-null request fields are
	 * applied. A non-blank {@code password} resets it. Username is immutable (not in the
	 * request).
	 * @throws ResourceNotFoundException if the user does not exist.
	 * @throws BadRequestException if the new email is already taken by another user.
	 */
	@Transactional
	public AdminUserResponse updateUser(Long id, UpdateUserRequest request) {
		Person person = personRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));

		User account = personUserMapper.toUser(person);
		if (account == null) {
			throw new ResourceNotFoundException("User not found: " + id);
		}

		StringBuilder changes = new StringBuilder();

		if (request.email() != null) {
			String email = request.email().trim();
			if (!email.equals(account.getEmail()) && personRepository.existsByEmailAndIdNot(email, id)) {
				throw new BadRequestException("A user with this email already exists");
			}
			if (!email.equals(account.getEmail())) {
				account.setEmail(email);
				changes.append(" email=").append(email);
			}
		}
		if (request.nickname() != null) {
			String nickname = normalizeNickname(request.nickname());
			if (!nickname.equals(account.getNickname())) {
				account.setNickname(nickname);
				changes.append(" nickname=").append(nickname == null ? "<cleared>" : nickname);
			}
		}
		if (request.role() != null && request.role() != account.getRole()) {
			account.setRole(request.role());
			changes.append(" role=").append(request.role());
		}
		if (request.active() != null && request.active() != account.getActive()) {
			account.setActive(request.active());
			changes.append(" active=").append(request.active());
		}
		if (request.parent() != null && request.parent() != account.getParent()) {
			account.setParent(request.parent());
			changes.append(" parent=").append(request.parent());
		}

		boolean passwordChanged = request.password() != null && !request.password().isBlank();
		if (passwordChanged) {
			account.setPassword(passwordEncoder.encode(request.password()));
			changes.append(" password=<reset>");
		}

		personWrites.updateAccount(person, account);

		auditService.log(account, AuditAction.USER_UPDATE, "Admin updated user: " + account.getUsername()
				+ (changes.length() > 0 ? changes.toString() : " (no changes)"));
		if (passwordChanged) {
			auditService.log(account, AuditAction.USER_PASSWORD_RESET,
					"Admin reset password for: " + account.getUsername());
		}
		return toAdminResponse(account);
	}

	private static AdminUserResponse toAdminResponse(User user) {
		return new AdminUserResponse(user.getId(), user.getUsername(), user.getNickname(), user.getEmail(),
				user.getRole(), Boolean.TRUE.equals(user.getActive()), Boolean.TRUE.equals(user.getParent()));
	}

	/**
	 * Trims a nickname, mapping a blank/absent value to {@code null} (no nickname set).
	 */
	private static String normalizeNickname(String nickname) {
		if (nickname == null || nickname.isBlank()) {
			return null;
		}
		return nickname.trim();
	}

}
