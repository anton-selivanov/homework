package com.homework.seed;

import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the user seeding invariants (person-first, create-only): accounts are created
 * only when they are absent — on the {@code person} rows, with the shadow {@code user}
 * rows owned by {@code PersonWrites} — so password resets done through the UI survive a
 * re-run, and a second run is a no-op.
 */
class UserSeederTest {

	private PersonRepository personRepository;

	private PersonWrites personWrites;

	private UserSeeder seeder;

	private List<SeedData.UserSeed> users;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		personWrites = mock(PersonWrites.class);
		PasswordEncoder encoder = mock(PasswordEncoder.class);
		when(encoder.encode(anyString())).thenAnswer(inv -> "ENC(" + inv.getArgument(0) + ")");
		seeder = new UserSeeder(personRepository, personWrites, encoder);
		users = List.of(new SeedData.UserSeed("alice", "alice@x.com", "ADMIN", true, "Boss", "secret"),
				new SeedData.UserSeed("Carol", "carol@x.com", "EDITOR", false, "Car", "secret"),
				new SeedData.UserSeed("reader", "reader@x.com", "READER", false, "Kid", "secret"),
				new SeedData.UserSeed("bob", "bob@x.com", "EDITOR", true, "Helper", "secret"));
	}

	@Test
	void createsAllFourUsersWhenNoneExist() {
		seeder.seedUsers(users);
		verify(personWrites, times(4)).createAccount(any(User.class));
	}

	@Test
	void aliceAndBobAreSeededAsParents() {
		seeder.seedUsers(users);
		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(personWrites, times(4)).createAccount(captor.capture());
		java.util.Map<String, Boolean> parents = captor.getAllValues()
			.stream()
			.collect(java.util.stream.Collectors.toMap(User::getUsername, u -> Boolean.TRUE.equals(u.getParent())));

		assertTrue(parents.get("alice"));
		assertTrue(parents.get("bob"));
		assertFalse(parents.get("Carol"));
		assertFalse(parents.get("reader"));
	}

	@Test
	void skipsOnlyTheExistingUser() {
		when(personRepository.existsByLogin("alice")).thenReturn(true);
		seeder.seedUsers(users);
		verify(personWrites, times(3)).createAccount(any(User.class));
	}

	@Test
	void neverTouchesExistingAccounts() {
		when(personRepository.existsByLogin(anyString())).thenReturn(true);
		seeder.seedUsers(users);
		verify(personWrites, never()).createAccount(any(User.class));
	}

	@Test
	void existingUsersCountsOnlyTheLoginsPresentInPerson() {
		when(personRepository.existsByLogin("alice")).thenReturn(true);
		when(personRepository.existsByLogin("bob")).thenReturn(false);

		int existing = seeder.existingUsers(List.of(new SeedData.UserSeed("alice", null, "EDITOR", false, null, null),
				new SeedData.UserSeed("bob", null, "READER", false, null, null),
				new SeedData.UserSeed("  ", null, null, null, null, null)));

		assertEquals(1, existing);
		assertEquals(0, seeder.existingUsers(null));
		assertEquals(0, seeder.existingUsers(List.of()));
	}

	@Test
	void storesACapturedHashVerbatimWithoutReEncoding() {
		// A seeder captured from a live account carries the account's bcrypt hash — it
		// must be stored verbatim (NOT passed through the encoder, which would
		// double-hash
		// it and break the login).
		String capturedHash = "$2a$10$captured";
		SeedData.UserSeed captured = new SeedData.UserSeed("captured", "c@x.com", "READER", false, "Cap", null,
				capturedHash);
		seeder.seedUsers(List.of(captured));

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(personWrites).createAccount(captor.capture());
		assertEquals(capturedHash, captor.getValue().getPassword());
	}

	@Test
	void encodesAPlaintextPasswordWhenNoHashIsPresent() {
		// The hand-authored path: a plaintext password is encoded on create (unchanged).
		SeedData.UserSeed handAuthored = new SeedData.UserSeed("hand", "h@x.com", "READER", false, "Hand", "s3cret");
		seeder.seedUsers(List.of(handAuthored));

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(personWrites).createAccount(captor.capture());
		assertEquals("ENC(s3cret)", captor.getValue().getPassword());
	}

	@Test
	void createsBobAccountWithEditorRole() {
		seeder.seedUsers(users);
		ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
		verify(personWrites, times(4)).createAccount(saved.capture());
		User bob = saved.getAllValues().stream().filter(u -> "bob".equals(u.getUsername())).findFirst().orElseThrow();
		assertEquals(Role.EDITOR, bob.getRole());
		assertEquals("bob@x.com", bob.getEmail());
	}

}
