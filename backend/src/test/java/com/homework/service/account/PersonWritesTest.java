package com.homework.service.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Person;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The person-first account write path (refactor plan 6.1 slice 1, person-only since the
 * slice 18 drop): the person row's sections carry the account state and are the single
 * write (there is no shadow row to keep in step), and a credential write never drops the
 * section's reset token.
 */
class PersonWritesTest {

	private PersonRepository personRepository;

	private PersonUserMapper mapper;

	private PersonWrites writes;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		mapper = new PersonUserMapper(new ObjectMapper());
		writes = new PersonWrites(personRepository, mapper, new ObjectMapper());
		when(personRepository.save(any(Person.class))).thenAnswer(inv -> {
			Person p = inv.getArgument(0);
			if (p.getId() == null) {
				p.setId(5L);
			}
			return p;
		});
	}

	@Test
	void createWritesThePersonSections() {
		User account = new User();
		account.setUsername("carol");
		account.setNickname("Bob");
		account.setEmail("carol@x.com");
		account.setRole(Role.EDITOR);
		account.setActive(true);
		account.setParent(false);
		account.setPassword("$2a$10$hash");

		Person saved = writes.createAccount(account);

		assertEquals(5L, saved.getId());
		assertEquals(5L, account.getId()); // the account id is stamped back onto the
											// shape
		assertTrue(saved.getName().contains("\"login\":\"carol\""));
		assertTrue(saved.getName().contains("\"nick\":\"Bob\""));
		assertTrue(saved.getPassword().contains("\"algorithm\":\"bcrypt\""));
		assertTrue(saved.getPassword().contains("\"hash\":\"$2a$10$hash\""));
		assertTrue(saved.getPermissions().contains("\"role\":\"editor\""));
		assertTrue(saved.getContacts().contains("\"email\":\"carol@x.com\""));
		assertNotNull(saved.getRegistered());
	}

	@Test
	void updatePreservesTheCredentialSectionsResetToken() {
		Person person = new Person();
		person.setId(9L);
		person.setName("{\"login\":\"carol\"}");
		person.setPassword(
				"{\"algorithm\":\"bcrypt\",\"hash\":\"old\",\"resetToken\":\"tk\",\"resetTokenExpiry\":\"2026-12-01T00:00:00Z\"}");
		person.setPermissions("{\"role\":\"editor\",\"active\":true,\"parent\":false}");
		person.setContacts("{\"email\":\"carol@x.com\"}");

		User account = mapper.toUser(person);
		account.setPassword("$2a$10$new");
		writes.updateAccount(person, account);

		assertTrue(person.getPassword().contains("\"hash\":\"$2a$10$new\""));
		// The reset token the section carried survives the write (the legacy User shape
		// does not model it — a plain re-serialization would drop it).
		assertTrue(person.getPassword().contains("\"resetToken\":\"tk\""));
		assertTrue(person.getPassword().contains("\"resetTokenExpiry\""));
	}

	@Test
	void updateAppliesTheMergedAccountStateToTheSections() {
		Person person = new Person();
		person.setId(9L);
		person.setName("{\"login\":\"carol\"}");
		person.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"old\"}");
		person.setPermissions("{\"role\":\"reader\",\"active\":true,\"parent\":false}");
		person.setContacts("{\"email\":\"carol@x.com\"}");

		User account = mapper.toUser(person);
		account.setRole(Role.ADMIN);
		account.setActive(false);
		account.setNickname("Boss");
		writes.updateAccount(person, account);

		assertTrue(person.getPermissions().contains("\"role\":\"admin\""));
		assertTrue(person.getPermissions().contains("\"active\":false"));
		assertTrue(person.getName().contains("\"nick\":\"Boss\""));
		// the untouched credential hash round-trips
		assertTrue(person.getPassword().contains("\"hash\":\"old\""));
	}

	@Test
	void settingsFlowWritesSettingsAndClearsTheNicknameWhenBlank() {
		Person person = new Person();
		person.setId(7L);
		person.setName("{\"login\":\"carol\",\"nick\":\"Car\"}");
		person.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"old\"}");
		person.setPermissions("{\"role\":\"editor\",\"active\":true,\"parent\":false}");
		person.setContacts("{\"email\":\"carol@x.com\"}");

		User account = mapper.toUser(person);
		account.setSettings("{\"layoutColumns\":2}");
		account.setNickname(null); // the blank-request convention: null clears
		writes.updateSettingsSection(person, account);

		assertEquals("{\"layoutColumns\":2}", person.getSettings());
		assertEquals("{\"login\":\"carol\"}", person.getName());
		assertNull(mapper.toUser(person).getNickname());
	}

}
