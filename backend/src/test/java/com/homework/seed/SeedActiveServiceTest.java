package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.UserSettings;
import com.homework.entity.Person;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.account.PersonWrites;
import com.homework.service.account.UserSettingsReader;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the admin's active-editable-seeder surface: the id is read from / written to
 * the current user's {@code person.settings} blob, a set preserves the other settings
 * fields (never clobbers them), a blank value clears it, and a non-existent seeder is
 * rejected before any write.
 */
class SeedActiveServiceTest {

	private final ObjectMapper objectMapper = new ObjectMapper();

	private PersonRepository personRepository;

	private PersonUserMapper mapper;

	private UserSettingsReader settingsReader;

	private PersonWrites personWrites;

	private SeedPackagesStore seedPackagesStore;

	private AuditService auditService;

	private SeedActiveService service;

	private User current;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		mapper = new PersonUserMapper(objectMapper);
		settingsReader = new UserSettingsReader(objectMapper);
		personWrites = mock(PersonWrites.class);
		seedPackagesStore = mock(SeedPackagesStore.class);
		auditService = mock(AuditService.class);
		service = new SeedActiveService(personRepository, mapper, settingsReader, personWrites, objectMapper,
				seedPackagesStore, auditService);
		current = new User();
		current.setId(7L);
		current.setRole(Role.ADMIN);
		current.setParent(true);
		current.setSettings("{}");
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(current);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private Person personRow() {
		Person p = new Person();
		p.setId(7L);
		p.setName("{\"login\":\"boss\"}");
		p.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"h\"}");
		p.setPermissions("{\"role\":\"admin\",\"active\":true,\"parent\":true}");
		p.setContacts("{\"email\":\"b@x.com\"}");
		p.setSettings(current.getSettings());
		return p;
	}

	private UserSettings writtenSettings() throws Exception {
		ArgumentCaptor<User> account = ArgumentCaptor.forClass(User.class);
		verify(personWrites).updateSettingsSection(any(Person.class), account.capture());
		return objectMapper.readValue(account.getValue().getSettings(), UserSettings.class);
	}

	@Test
	void getReturnsActiveSeederIdWhenSet() {
		current.setSettings("{\"layoutColumns\":2,\"activeSeederId\":\"quizzes\"}");
		assertEquals("quizzes", service.getActiveSeederId());
	}

	@Test
	void getReturnsNullWhenNotSet() {
		current.setSettings("{\"layoutColumns\":2}");
		assertNull(service.getActiveSeederId());
	}

	@Test
	void setStoresActiveIdAndPreservesOtherSettings() throws Exception {
		current.setSettings("{\"layoutColumns\":2,\"nameDisplay\":\"USERNAMES\"}");
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));
		when(seedPackagesStore.get("guide")).thenReturn(new SeedPackage("guide", "Guide", "d", null));

		String active = service.setActiveSeederId("guide");

		assertEquals("guide", active);
		UserSettings written = writtenSettings();
		assertEquals("guide", written.activeSeederId());
		assertEquals(2, written.layoutColumns());
		assertEquals("USERNAMES", written.nameDisplay());
		verify(auditService).log(any(User.class), eq(AuditAction.SEED_ACTIVE), any());
	}

	@Test
	void setClearsActiveIdWhenBlank() throws Exception {
		current.setSettings("{\"layoutColumns\":2,\"activeSeederId\":\"quizzes\"}");
		when(personRepository.findById(7L)).thenReturn(Optional.of(personRow()));

		String active = service.setActiveSeederId("   ");

		assertNull(active);
		UserSettings written = writtenSettings();
		assertNull(written.activeSeederId());
		assertEquals(2, written.layoutColumns());
	}

	@Test
	void setThrowsNotFoundForAnUnknownSeeder() {
		when(seedPackagesStore.get("ghost")).thenThrow(new ResourceNotFoundException("Seeder 'ghost' does not exist"));

		assertThrows(ResourceNotFoundException.class, () -> service.setActiveSeederId("ghost"));
		verify(personWrites, never()).updateSettingsSection(any(Person.class), any(User.class));
	}

}
