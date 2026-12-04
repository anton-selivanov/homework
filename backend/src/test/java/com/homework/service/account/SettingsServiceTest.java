package com.homework.service.account;

import com.homework.security.SubjectAccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.SettingsResponse;
import com.homework.dto.account.UserSettingsRequest;
import com.homework.entity.Person;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.security.CurrentUser;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.util.Paging;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the personal-settings service: stored JSON round-trips, the parent flag is
 * surfaced, and a kid cannot set a parent subject as default (403).
 */
class SettingsServiceTest {

	private PersonRepository personRepository;

	private SubjectAccess subjectAccess;

	private AuditService auditService;

	private PersonWrites personWrites;

	private SettingsService service;

	private User current;

	private final UUID subjectId = UUID.randomUUID();

	private final UUID fav1 = UUID.randomUUID();

	private final UUID fav2 = UUID.randomUUID();

	private final UUID fav3 = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		subjectAccess = mock(SubjectAccess.class);
		auditService = mock(AuditService.class);
		personWrites = mock(PersonWrites.class);
		service = new SettingsService(personRepository, subjectAccess, new ObjectMapper(),
				new UserSettingsReader(new ObjectMapper()), auditService, personWrites,
				new PersonUserMapper(new ObjectMapper()));
		authenticateAs(true);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(boolean parent) {
		authenticateAs(Role.EDITOR, parent);
	}

	private void authenticateAs(Role role, boolean parent) {
		current = new User();
		current.setId(7L);
		current.setRole(role);
		current.setParent(parent);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(current);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	/**
	 * The person row behind the authenticated context — the sections materialize back to
	 * the same account shape (the mapper is the shared definition both ways).
	 */
	private Person personRow() {
		Person p = new Person();
		p.setId(7L);
		p.setName(current.getNickname() == null ? "{\"login\":\"tester\"}"
				: "{\"login\":\"tester\",\"nick\":\"" + current.getNickname() + "\"}");
		p.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"h\"}");
		p.setPermissions("{\"role\":\"" + current.getRole().name().toLowerCase() + "\",\"active\":true,\"parent\":"
				+ current.getParent() + "}");
		p.setContacts("{\"email\":\"t@x.com\"}");
		p.setSettings(current.getSettings());
		return p;
	}

	/** The account shape the settings flow wrote (the person-first write target). */
	private User capturedAccount() {
		ArgumentCaptor<User> account = ArgumentCaptor.forClass(User.class);
		verify(personWrites).updateSettingsSection(any(Person.class), account.capture());
		return account.getValue();
	}

	@Test
	void getReturnsParentFlagAndParsedSettings() {
		current.setSettings("{\"defaultSubjectId\":\"" + subjectId + "\",\"layoutColumns\":2}");

		SettingsResponse response = service.getSettings();

		assertTrue(response.parent());
		assertEquals(subjectId, response.settings().defaultSubjectId());
		assertEquals(2, response.settings().layoutColumns());
	}

	@Test
	void getReturnsCurrentNickname() {
		current.setNickname("Momo");

		SettingsResponse response = service.getSettings();

		assertEquals("Momo", response.nickname());
	}

	@Test
	void updateStoresFavouritesAndAuditsOnThePersonRow() {
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service.updateSettings(new UserSettingsRequest(subjectId, null, 2, false, null,
				true, List.of(fav1, fav2, fav3), "NICKNAMES", null));

		assertTrue(response.settings().favouritePostsEnabled());
		assertEquals(List.of(fav1, fav2, fav3), response.settings().favouriteIds());
		assertTrue(capturedAccount().getSettings().contains("\"favouritePostsEnabled\":true"));
		assertTrue(capturedAccount().getSettings()
			.contains("\"favouriteIds\":[\"" + fav1 + "\",\"" + fav2 + "\",\"" + fav3 + "\"]"));
		verify(auditService).log(any(User.class), eq(AuditAction.SETTINGS_UPDATE), any());
	}

	@Test
	void updateIgnoresLegacyLayoutModeAndStoresColumns() {
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service
			.updateSettings(new UserSettingsRequest(subjectId, "single", 1, null, null, null, null, null, null));

		// The legacy mode string is accepted for old clients but dropped; the numeric
		// count is stored.
		assertEquals(1, response.settings().layoutColumns());
		assertNull(response.settings().layoutMode());
	}

	@Test
	void kidCannotSetParentSubjectAsDefault() {
		authenticateAs(false);
		doThrow(new AccessDeniedException("denied")).when(subjectAccess).assertSubjectVisible(subjectId);

		assertThrows(AccessDeniedException.class, () -> service
			.updateSettings(new UserSettingsRequest(subjectId, null, 2, null, null, null, null, null, null)));
	}

	@Test
	void updateAllowsNullDefaultSubjectForKid() {
		authenticateAs(false);
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service
			.updateSettings(new UserSettingsRequest(null, null, 1, null, null, null, null, null, null));

		assertFalse(response.parent());
		assertNull(response.settings().defaultSubjectId());
		assertEquals(1, response.settings().layoutColumns());
	}

	@Test
	void updatePersistsOwnNickname() {
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service
			.updateSettings(new UserSettingsRequest(subjectId, null, 2, true, null, null, null, null, "Car"));

		assertEquals("Car", response.nickname());
		assertEquals("Car", capturedAccount().getNickname());
		verify(auditService).log(any(User.class), eq(AuditAction.SETTINGS_UPDATE), any());
	}

	@Test
	void updateClearsOwnNicknameWhenBlank() {
		current.setNickname("Car");
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service
			.updateSettings(new UserSettingsRequest(subjectId, null, 2, true, null, null, null, null, "   "));

		assertNull(response.nickname());
		assertNull(capturedAccount().getNickname());
	}

	@Test
	void updateKeepsPageSizeForEditor() {
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service
			.updateSettings(new UserSettingsRequest(subjectId, null, 2, true, 50, null, null, null, null));

		assertEquals(50, response.settings().pageSize());
		assertTrue(capturedAccount().getSettings().contains("\"pageSize\":50"));
	}

	@Test
	void updatePinsPageSizeToDefaultForReader() {
		authenticateAs(Role.READER, true);
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		SettingsResponse response = service
			.updateSettings(new UserSettingsRequest(subjectId, null, 2, true, 50, null, null, null, null));

		assertEquals(Paging.DEFAULT_SIZE, response.settings().pageSize());
		assertTrue(capturedAccount().getSettings().contains("\"pageSize\":10"));
		verify(auditService).log(any(User.class), eq(AuditAction.SETTINGS_UPDATE), any());
	}

}
