package com.homework.seed;

import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonWrites;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Creates the accounts a seed package defines (its {@code users} section): create-only
 * and idempotent — an account whose login already exists (and its password) is never
 * touched, so a UI password reset survives a re-run. Each account is a {@code person} row
 * written through {@link com.homework.service.account.PersonWrites}.
 */
@Component
public class UserSeeder {

	private static final Logger log = LoggerFactory.getLogger(UserSeeder.class);

	private final PersonRepository personRepository;

	private final PersonWrites personWrites;

	private final PasswordEncoder passwordEncoder;

	public UserSeeder(PersonRepository personRepository, PersonWrites personWrites, PasswordEncoder passwordEncoder) {
		this.personRepository = personRepository;
		this.personWrites = personWrites;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Creates the accounts a seed package defines (its {@code users} section),
	 * create-only and idempotent — an account whose login already exists (and its
	 * password) is never touched, so a UI password reset survives a re-run.
	 */
	public void seedUsers(List<SeedData.UserSeed> users) {
		if (users == null || users.isEmpty()) {
			return;
		}
		for (SeedData.UserSeed user : users) {
			if (user.username() == null || user.username().isBlank()) {
				continue;
			}
			if (personRepository.existsByLogin(user.username())) {
				log.info("User '{}' already exists - skipping", user.username());
				continue;
			}
			User account = new User();
			account.setUsername(user.username());
			account.setNickname(user.nickname());
			account.setEmail(user.email());
			account.setRole(user.role() != null && !user.role().isBlank() ? Role.valueOf(user.role()) : Role.READER);
			account.setActive(true);
			account.setParent(Boolean.TRUE.equals(user.parent()));
			account.setPassword(resolveCredential(user));
			personWrites.createAccount(account);
			log.info("Created user '{}' (role={}, parent={}, id={})", user.username(), account.getRole(),
					account.getParent(), account.getId());
		}
	}

	/**
	 * The credential hash to store for a seed account. A captured account carries a
	 * pre-computed {@code passwordHash} (the live account's bcrypt hash) — stored
	 * verbatim so it is never re-encoded. Otherwise the hand-authored plaintext
	 * {@code password} is encoded (falling back to the create-only default).
	 */
	private String resolveCredential(SeedData.UserSeed user) {
		if (user.passwordHash() != null && !user.passwordHash().isBlank()) {
			return user.passwordHash();
		}
		String password = user.password() != null && !user.password().isBlank() ? user.password() : "changeme";
		return passwordEncoder.encode(password);
	}

	/**
	 * How many of the given seed accounts already exist (matched by login — the same
	 * idempotency key {@link #seedUsers} creates against). Accounts are never flagged in
	 * {@code specs.seed} (and a drop never removes them), so this presence count IS the
	 * "seeded" state of a seeder's user section.
	 */
	public int existingUsers(List<SeedData.UserSeed> users) {
		if (users == null || users.isEmpty()) {
			return 0;
		}
		int existing = 0;
		for (SeedData.UserSeed user : users) {
			if (user.username() != null && !user.username().isBlank()
					&& personRepository.existsByLogin(user.username())) {
				existing++;
			}
		}
		return existing;
	}

}
