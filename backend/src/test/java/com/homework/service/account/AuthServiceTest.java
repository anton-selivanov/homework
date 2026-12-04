package com.homework.service.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.LoginRequest;
import com.homework.dto.account.LoginResponse;
import com.homework.dto.account.PasswordResetResponse;
import com.homework.entity.Person;
import com.homework.carrier.User;
import com.homework.exception.AccountDisabledException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.exception.InvalidCredentialsException;
import com.homework.repository.PersonRepository;
import com.homework.security.JwtService;
import com.homework.service.audit.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the login acceptance matrix on the {@code person} table (step 4.1): the
 * sign-in handle at {@code name.login}, the bcrypt hash at {@code password.hash}, the
 * active gate at {@code permissions.active} — plus the issued token response shape and
 * the admin reset's person-first write.
 */
class AuthServiceTest {

	private PersonRepository personRepository;

	private PersonWrites personWrites;

	private PasswordEncoder passwordEncoder;

	private JwtService jwtService;

	private AuditService auditService;

	private AuthService authService;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		personWrites = mock(PersonWrites.class);
		passwordEncoder = mock(PasswordEncoder.class);
		auditService = mock(AuditService.class);
		jwtService = mock(JwtService.class);
		PersonUserMapper mapper = new PersonUserMapper(new ObjectMapper());
		authService = new AuthService(personRepository, personWrites, mapper, auditService, passwordEncoder,
				jwtService);
	}

	/** A person row in the backfill's shape. */
	private Person person(boolean active) {
		Person p = new Person();
		p.setId(7L);
		p.setName("{\"login\":\"Carol\",\"nick\":\"Car\"}");
		p.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$hash\"}");
		p.setPermissions("{\"role\":\"editor\",\"active\":" + active + ",\"parent\":true}");
		p.setContacts("{\"email\":\"carol@x.com\"}");
		return p;
	}

	@Test
	void validActiveUserLogsInAndReceivesToken() {
		Person carol = person(true);
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(carol));
		when(passwordEncoder.matches("pw", "$2a$10$hash")).thenReturn(true);
		when(jwtService.generateToken(any(), anyString())).thenReturn("jwt-token");

		LoginResponse response = authService.login(new LoginRequest("Carol", "pw"));

		assertEquals(7L, response.id());
		assertEquals("Carol", response.username());
		assertEquals("carol@x.com", response.email());
		assertEquals("EDITOR", response.role());
		assertEquals(true, response.parent());
		assertEquals("jwt-token", response.token());
		ArgumentCaptor<User> actor = ArgumentCaptor.forClass(User.class);
		verify(auditService).log(actor.capture(), org.mockito.ArgumentMatchers.eq("LOGIN_SUCCESS"),
				org.mockito.ArgumentMatchers.anyString());
		assertEquals(7L, actor.getValue().getId());
		assertEquals("Carol", actor.getValue().getUsername());
	}

	@Test
	void unknownUserFailsWithInvalidCredentials() {
		when(personRepository.findByLogin("ghost")).thenReturn(Optional.empty());

		InvalidCredentialsException ex = assertThrows(InvalidCredentialsException.class,
				() -> authService.login(new LoginRequest("ghost", "pw")));
		assertEquals("Invalid credentials", ex.getMessage());
	}

	@Test
	void wrongPasswordFailsWithInvalidCredentials() {
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(person(true)));
		when(passwordEncoder.matches("pw", "$2a$10$hash")).thenReturn(false);

		assertThrows(InvalidCredentialsException.class, () -> authService.login(new LoginRequest("Carol", "pw")));
	}

	@Test
	void disabledAccountIsRejected() {
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(person(false)));
		when(passwordEncoder.matches("pw", "$2a$10$hash")).thenReturn(true);

		AccountDisabledException ex = assertThrows(AccountDisabledException.class,
				() -> authService.login(new LoginRequest("Carol", "pw")));
		assertEquals("Account is not active", ex.getMessage());
	}

	@Test
	void adminResetPasswordUpdatesThePersonRow() {
		Person carol = person(true);
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(carol));
		when(passwordEncoder.encode("newpw")).thenReturn("$2a$10$new");

		PasswordResetResponse response = authService.resetPasswordByUsername("Carol", "newpw");

		assertEquals(true, response.success());
		ArgumentCaptor<User> account = ArgumentCaptor.forClass(User.class);
		verify(personWrites).updateAccount(eq(carol), account.capture());
		assertEquals("$2a$10$new", account.getValue().getPassword());
		verify(auditService).log(any(User.class), org.mockito.ArgumentMatchers.eq("PASSWORD_RESET_BY_ADMIN"),
				anyString());
	}

	@Test
	void adminResetForUnknownUserIsNotFound() {
		when(personRepository.findByLogin("ghost")).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> authService.resetPasswordByUsername("ghost", "newpw"));
	}

}
