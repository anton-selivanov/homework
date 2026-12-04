package com.homework.seed;

import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.config.SeedPackagesProperties;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The first-boot admin bootstrap (the "default seeder — just the admin user"): it creates
 * the guaranteed ADMIN account only when absent (so a UI password reset survives a
 * restart), uses a configured password when set, and otherwise generates one (logged by
 * the runner).
 */
class AdminBootstrapTest {

	private PersonRepository personRepository;

	private PersonWrites personWrites;

	private PasswordEncoder encoder;

	private SeedPackagesProperties properties;

	private AdminBootstrap bootstrap;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		personWrites = mock(PersonWrites.class);
		encoder = mock(PasswordEncoder.class);
		when(encoder.encode(anyString())).thenAnswer(inv -> "ENC(" + inv.getArgument(0) + ")");
		properties = new SeedPackagesProperties();
		properties.setAdminUsername("admin");
		properties.setAdminPassword("");
		bootstrap = new AdminBootstrap(personRepository, personWrites, encoder, properties);
	}

	@Test
	void createsTheAdminWhenAbsent() {
		when(personRepository.existsByLogin("admin")).thenReturn(false);

		bootstrap.run(null);

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(personWrites).createAccount(captor.capture());
		User admin = captor.getValue();
		assertEquals("admin", admin.getUsername());
		assertEquals(Role.ADMIN, admin.getRole());
		assertNotNull(admin.getPassword(), "the password is generated and encoded");
		assertTrue(admin.getPassword().startsWith("ENC("), "the generated password is the one encoded");
	}

	@Test
	void usesTheConfiguredPasswordWhenSet() {
		properties.setAdminPassword("s3cret");
		when(personRepository.existsByLogin("admin")).thenReturn(false);

		bootstrap.run(null);

		verify(encoder).encode("s3cret");
	}

	@Test
	void neverTouchesAnExistingAdmin() {
		when(personRepository.existsByLogin("admin")).thenReturn(true);

		bootstrap.run(null);

		verify(personWrites, never()).createAccount(any(User.class));
	}

}
