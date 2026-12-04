package com.homework.seed;

import com.homework.StartupOrder;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.config.SeedPackagesProperties;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonWrites;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * The guaranteed first-boot ADMIN account — the "default seeder" that makes just the
 * admin user (everything else stays an explicit admin-page action). Create-only and
 * idempotent: an existing admin (or any account with the same login) is never touched, so
 * a password reset through the UI survives a restart.
 *
 * <p>
 * The login is {@code app.seed.admin.username} (default {@code admin}) and the password
 * {@code app.seed.admin.password}; when no password is configured a random one is
 * generated and — the usual first-boot convention — written to the log so the operator
 * can read it on first launch. This is the standard "seed the first admin" step other
 * apps do, not a seeder: it runs on every launch, but only ever <i>creates</i> the
 * account.
 */
@Component
@Order(StartupOrder.ADMIN_BOOTSTRAP)
@EnableConfigurationProperties(SeedPackagesProperties.class)
public class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

	/**
	 * The alphabet for a generated first-boot password (unambiguous lowercase letters +
	 * digits).
	 */
	private static final String PASSWORD_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

	private final PersonRepository personRepository;

	private final PersonWrites personWrites;

	private final PasswordEncoder passwordEncoder;

	private final SeedPackagesProperties properties;

	public AdminBootstrap(PersonRepository personRepository, PersonWrites personWrites, PasswordEncoder passwordEncoder,
			SeedPackagesProperties properties) {
		this.personRepository = personRepository;
		this.personWrites = personWrites;
		this.passwordEncoder = passwordEncoder;
		this.properties = properties;
	}

	@Override
	public void run(ApplicationArguments args) {
		String username = properties.getAdminUsername();
		if (personRepository.existsByLogin(username)) {
			log.info("Admin account '{}' already exists - skipping first-boot creation", username);
			return;
		}
		String configuredPassword = properties.getAdminPassword();
		String password = (configuredPassword != null && !configuredPassword.isBlank()) ? configuredPassword
				: generatePassword();
		User account = new User();
		account.setUsername(username);
		account.setNickname("Administrator");
		account.setEmail(username + "@homework.example");
		account.setRole(Role.ADMIN);
		account.setActive(true);
		account.setParent(true);
		account.setPassword(passwordEncoder.encode(password));
		personWrites.createAccount(account);
		log.info("First boot: created the admin account.  Login: {}   Password: {}", username, password);
	}

	/** A 16-character random first-boot password. */
	private static String generatePassword() {
		SecureRandom random = new SecureRandom();
		StringBuilder builder = new StringBuilder(PASSWORD_ALPHABET.length() - 4);
		for (int i = 0; i < PASSWORD_ALPHABET.length() - 4; i++) {
			builder.append(PASSWORD_ALPHABET.charAt(random.nextInt(PASSWORD_ALPHABET.length())));
		}
		return builder.toString();
	}

}
