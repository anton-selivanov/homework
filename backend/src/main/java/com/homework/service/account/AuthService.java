package com.homework.service.account;

import com.homework.dto.account.LoginRequest;
import com.homework.dto.account.LoginResponse;
import com.homework.dto.account.PasswordResetResponse;
import com.homework.entity.Person;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import com.homework.exception.InvalidCredentialsException;
import com.homework.exception.AccountDisabledException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.security.JwtService;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authentication service: verifies credentials, audits login outcomes, and issues JWT
 * tokens; also handles admin-initiated password resets.
 *
 * <p>
 * Login reads the {@code person} table: the sign-in handle lives at {@code name.login},
 * the bcrypt hash at {@code password.hash}, the active gate at
 * {@code permissions.active}. Account management writes land on the same {@code person}
 * row (via {@link PersonWrites}) in the caller's transaction, so the enforcer never sees
 * a stale role, flag, or hash.
 */
@Service
public class AuthService {

	private final PersonRepository personRepository;

	private final PersonWrites personWrites;

	private final PersonUserMapper personUserMapper;

	private final AuditService auditService;

	private final PasswordEncoder passwordEncoder;

	private final JwtService jwtService;

	public AuthService(PersonRepository personRepository, PersonWrites personWrites, PersonUserMapper personUserMapper,
			AuditService auditService, PasswordEncoder passwordEncoder, JwtService jwtService) {
		this.personRepository = personRepository;
		this.personWrites = personWrites;
		this.personUserMapper = personUserMapper;
		this.auditService = auditService;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
	}

	/**
	 * Verifies credentials against the person row and issues a JWT. One transaction so
	 * the audit entry and the (read-only) lookups share consistent state.
	 */
	@Transactional
	public LoginResponse login(LoginRequest request) {
		Optional<Person> personOptional = personRepository.findByLogin(request.username());

		if (personOptional.isEmpty()) {
			auditService.log(null, AuditAction.LOGIN_FAILED, "User not found: " + request.username());
			throw new InvalidCredentialsException("Invalid credentials");
		}

		Person person = personOptional.get();
		User account = personUserMapper.toUser(person);

		if (account == null || account.getPassword() == null
				|| !passwordEncoder.matches(request.password(), account.getPassword())) {
			auditService.log(account, AuditAction.LOGIN_FAILED, "Wrong password for user: " + request.username());
			throw new InvalidCredentialsException("Invalid credentials");
		}

		if (!Boolean.TRUE.equals(account.getActive())) {
			auditService.log(account, AuditAction.LOGIN_FAILED, "Account not active: " + request.username());
			throw new AccountDisabledException("Account is not active");
		}

		auditService.log(account, AuditAction.LOGIN_SUCCESS, "User logged in: " + request.username());

		String token = jwtService.generateToken(person.getId(), request.username());

		return new LoginResponse(person.getId(), request.username(), account.getEmail(),
				account.getRole() != null ? account.getRole().name() : "READER",
				Boolean.TRUE.equals(account.getParent()), token);
	}

	/**
	 * Resets a user's password (admin-only): the person row is the single write target
	 * (see {@link PersonWrites}).
	 * @throws ResourceNotFoundException if the target user does not exist.
	 */
	@Transactional
	public PasswordResetResponse resetPasswordByUsername(String targetUsername, String newPassword) {
		Person person = personRepository.findByLogin(targetUsername)
			.orElseThrow(() -> new ResourceNotFoundException("User not found: " + targetUsername));

		User account = personUserMapper.toUser(person);
		account.setPassword(passwordEncoder.encode(newPassword));
		personWrites.updateAccount(person, account);

		auditService.log(account, AuditAction.PASSWORD_RESET_BY_ADMIN,
				"Password reset by admin for: " + account.getUsername());

		return new PasswordResetResponse(true, "Password has been reset successfully for user: " + targetUsername);
	}

}
