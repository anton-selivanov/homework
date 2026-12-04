package com.homework.service.account;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.homework.service.audit.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the staff-only user lookup and the admin create/update account flow —
 * person-first (refactor plan 6.1 slice 1): the reads and writes below go to the
 * {@code person} rows; {@code PersonWrites} owns the shadow {@code user} row.
 */
class UserServiceTest {

	private PersonRepository personRepository;

	private PasswordEncoder passwordEncoder;

	private AuditService auditService;

	private PersonWrites personWrites;

	private UserService userService;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		passwordEncoder = mock(PasswordEncoder.class);
		auditService = mock(AuditService.class);
		personWrites = mock(PersonWrites.class);
		PersonUserMapper mapper = new PersonUserMapper(new ObjectMapper());
		userService = new UserService(personRepository, personWrites, mapper, passwordEncoder, auditService);
	}

	/** A person row in the backfill shape. */
	private Person person(long id, String login, String nick, String email, Role role, boolean active, boolean parent) {
		Person p = new Person();
		p.setId(id);
		p.setName(nick == null ? "{\"login\":\"" + login + "\"}"
				: "{\"login\":\"" + login + "\",\"nick\":\"" + nick + "\"}");
		p.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$hash\"}");
		p.setPermissions(
				"{\"role\":\"" + role.name().toLowerCase() + "\",\"active\":" + active + ",\"parent\":" + parent + "}");
		p.setContacts("{\"email\":\"" + email + "\"}");
		return p;
	}

	@Test
	void mapsStaffUsersToLightweightResponses() {
		Person editor = person(1L, "alice", "Boss", "alice@x.com", Role.EDITOR, true, false);
		Person admin = person(2L, "Carol", null, "carol@x.com", Role.ADMIN, true, false);
		Person reader = person(3L, "reader", "Kid", "reader@x.com", Role.READER, true, false);
		when(personRepository.findAll()).thenReturn(List.of(editor, admin, reader));

		List<UserResponse> responses = userService.listStaffUsers();

		// Only the staff roles surface (the picker contract), ordered by id.
		assertEquals(2, responses.size());
		assertEquals(1L, responses.get(0).id());
		assertEquals("alice", responses.get(0).username());
		assertEquals("Boss", responses.get(0).nickname());
		assertEquals(Role.EDITOR, responses.get(0).role());
		assertEquals(2L, responses.get(1).id());
		assertEquals(null, responses.get(1).nickname());
		assertEquals(Role.ADMIN, responses.get(1).role());
	}

	@Test
	void listAllUsersMapsEveryAccountWithFullFields() {
		when(personRepository.findAll())
			.thenReturn(List.of(person(3L, "reader", null, "reader@x.com", Role.READER, true, false),
					person(1L, "alice", "Boss", "alice@x.com", Role.ADMIN, true, true)));

		List<AdminUserResponse> responses = userService.listAllUsers();

		assertEquals(2, responses.size());
		// ordered by id asc
		assertEquals(1L, responses.get(0).id());
		assertEquals("alice", responses.get(0).username());
		assertEquals("Boss", responses.get(0).nickname());
		assertEquals("alice@x.com", responses.get(0).email());
		assertEquals(Role.ADMIN, responses.get(0).role());
		assertTrue(responses.get(0).active());
		assertTrue(responses.get(0).parent());
	}

	@Test
	void createWritesThePersonRowAndAudits() {
		when(passwordEncoder.encode("secret")).thenReturn("$hash$");
		Person saved = new Person();
		saved.setId(42L);
		when(personWrites.createAccount(any(User.class))).thenReturn(saved);

		AdminUserResponse response = userService
			.createUser(new CreateUserRequest("reader", null, "reader@x.com", "secret", null, null, null));

		assertEquals(42L, response.id());
		assertEquals("reader", response.username());
		assertEquals(Role.READER, response.role());
		assertTrue(response.active());
		assertTrue(!response.parent());
		verify(personWrites).createAccount(any(User.class));
		verify(auditService).log(any(User.class), eq("USER_CREATE"), anyString());
	}

	@Test
	void createUserHonoursProvidedRoleAndFlags() {
		when(passwordEncoder.encode("secret")).thenReturn("$hash$");
		Person saved = new Person();
		saved.setId(43L);
		when(personWrites.createAccount(any(User.class))).thenReturn(saved);

		AdminUserResponse response = userService
			.createUser(new CreateUserRequest("editor", "Car", "ed@x.com", "secret", Role.EDITOR, true, true));

		assertEquals(Role.EDITOR, response.role());
		assertTrue(response.parent());
	}

	@Test
	void createUserRejectsDuplicateUsername() {
		when(personRepository.existsByLogin("taken")).thenReturn(true);

		BadRequestException ex = assertThrows(BadRequestException.class, () -> userService
			.createUser(new CreateUserRequest("taken", null, "a@x.com", "secret", null, null, null)));
		assertEquals("A user with this username already exists", ex.getMessage());
		verify(personWrites, never()).createAccount(any(User.class));
	}

	@Test
	void createUserRejectsDuplicateEmail() {
		when(personRepository.existsByEmail("dup@x.com")).thenReturn(true);

		assertThrows(BadRequestException.class, () -> userService
			.createUser(new CreateUserRequest("fresh", null, "dup@x.com", "secret", null, null, null)));
		verify(personWrites, never()).createAccount(any(User.class));
	}

	@Test
	void updateUserAppliesOnlyProvidedFieldsAndAudits() {
		Person existing = person(9L, "Carol", null, "carol@x.com", Role.EDITOR, true, false);
		when(personRepository.findById(9L)).thenReturn(Optional.of(existing));

		AdminUserResponse response = userService.updateUser(9L,
				new UpdateUserRequest("carol@x.com", "Car", Role.ADMIN, false, null, null));

		assertEquals(Role.ADMIN, response.role());
		assertTrue(!response.active());
		assertTrue(!response.parent()); // unchanged
		ArgumentCaptor<User> account = ArgumentCaptor.forClass(User.class);
		verify(personWrites).updateAccount(eq(existing), account.capture());
		assertEquals("Car", account.getValue().getNickname());
		assertEquals(Boolean.FALSE, account.getValue().getParent());
		verify(auditService).log(any(User.class), eq("USER_UPDATE"), anyString());
	}

	@Test
	void updateUserResetsPasswordWhenProvidedAndAuditsSeparately() {
		Person existing = person(9L, "Carol", null, "carol@x.com", Role.EDITOR, true, false);
		when(personRepository.findById(9L)).thenReturn(Optional.of(existing));
		when(passwordEncoder.encode("newpw")).thenReturn("$2a$10$new");

		userService.updateUser(9L, new UpdateUserRequest(null, null, null, null, null, "newpw"));

		verify(passwordEncoder).encode("newpw");
		ArgumentCaptor<User> account = ArgumentCaptor.forClass(User.class);
		verify(personWrites).updateAccount(eq(existing), account.capture());
		assertEquals("$2a$10$new", account.getValue().getPassword());
		verify(auditService).log(any(User.class), eq("USER_UPDATE"), anyString());
		verify(auditService).log(any(User.class), eq("USER_PASSWORD_RESET"), anyString());
	}

	@Test
	void updateUserRejectsEmailTakenByAnotherUser() {
		Person existing = person(9L, "Carol", null, "carol@x.com", Role.EDITOR, true, false);
		when(personRepository.findById(9L)).thenReturn(Optional.of(existing));
		when(personRepository.existsByEmailAndIdNot("taken@x.com", 9L)).thenReturn(true);

		assertThrows(BadRequestException.class,
				() -> userService.updateUser(9L, new UpdateUserRequest("taken@x.com", null, null, null, null, null)));
		verify(personWrites, never()).updateAccount(any(Person.class), any(User.class));
	}

	@Test
	void updateUserUnknownIdIsNotFound() {
		when(personRepository.findById(999L)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class,
				() -> userService.updateUser(999L, new UpdateUserRequest(null, null, null, null, null, null)));
	}

}
