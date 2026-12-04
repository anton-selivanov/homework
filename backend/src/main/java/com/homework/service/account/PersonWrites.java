package com.homework.service.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.entity.Person;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * The account write path (see {@code docs/DATA_MODEL.md}): account management — admin
 * create/update ({@code UserService}), the personal settings flow
 * ({@code SettingsService}), the admin password reset ({@code AuthService}) and the
 * account seed ({@code UserSeeder}) — writes the {@code person} row (the 5-table model's
 * actor table) as the <b>single source of truth</b>, in the caller's transaction; there
 * is no second write to keep in step.
 *
 * <p>
 * The sections are (re)serialized through {@link PersonUserMapper} — the one definition
 * per section shared with the read materializer — except the credential section, which is
 * <em>merged</em>: {@code password.resetToken} / {@code
 * resetTokenExpiry} (reserved for the future self-service reset flow) survive every
 * write, because the in-memory {@code User} shape does not model them and a plain
 * re-serialization from it would drop them.
 */
@Component
public class PersonWrites {

	private static final Logger log = LoggerFactory.getLogger(PersonWrites.class);

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	private final ObjectMapper objectMapper;

	public PersonWrites(PersonRepository personRepository, PersonUserMapper mapper, ObjectMapper objectMapper) {
		this.personRepository = personRepository;
		this.mapper = mapper;
		this.objectMapper = objectMapper;
	}

	/**
	 * Creates an account: a fresh {@code person} row (its identity id becomes the account
	 * id, stamped back onto the account shape for the caller).
	 * @param account the account shape the sections serialize from (username, optional
	 * nickname, email, role, active, parent, the encoded password)
	 * @return the saved {@code person} row (carrying the account id).
	 */
	public Person createAccount(User account) {
		Person person = new Person();
		person.setName(mapper.nameJson(account));
		person.setPassword(mapper.passwordJson(account));
		person.setPermissions(mapper.permissionsJson(account));
		person.setContacts(mapper.contactsJson(account));
		person.setSettings(account.getSettings());
		person.setRegistered(Instant.now());
		person.setUpdated(Instant.now());
		Person saved = personRepository.save(person);
		account.setId(saved.getId());
		log.debug("Account created: person row id={} (login={})", saved.getId(), account.getUsername());
		return saved;
	}

	/**
	 * Applies the given (already merged) account state to an existing {@code person} row:
	 * the name/permissions/contacts/settings sections from the account, the credential
	 * section merged (its reset token survives).
	 * @param person the row to update (fetched by the caller)
	 * @param account the full account shape (unchanged fields carried over from the row's
	 * materialization — {@link PersonUserMapper#toUser})
	 * @return the saved {@code person} row.
	 */
	public Person updateAccount(Person person, User account) {
		person.setName(mapper.nameJson(account));
		person.setPassword(mergedPassword(person.getPassword(), account.getPassword()));
		person.setPermissions(mapper.permissionsJson(account));
		person.setContacts(mapper.contactsJson(account));
		person.setSettings(account.getSettings());
		person.setUpdated(Instant.now());
		Person saved = personRepository.save(person);
		log.debug("Account updated: person row id={} (login={})", saved.getId(), account.getUsername());
		return saved;
	}

	/**
	 * The settings flow's write: the personal settings blob (and the account's nickname —
	 * the caller applies the request's set/clear to the materialized shape first) onto
	 * the {@code person} row.
	 */
	public Person updateSettingsSection(Person person, User account) {
		person.setName(mapper.nameJson(account));
		person.setSettings(account.getSettings());
		person.setUpdated(Instant.now());
		Person saved = personRepository.save(person);
		log.debug("Account settings updated: person row id={} (login={})", saved.getId(), account.getUsername());
		return saved;
	}

	// ------------------------------------------------------------------
	// Section helpers
	// ------------------------------------------------------------------

	/**
	 * The credential section after a write: {@code {algorithm, hash}} with the account's
	 * (possibly new) hash — any {@code resetToken} / {@code resetTokenExpiry} the section
	 * already carries is preserved (see the class note).
	 */
	private String mergedPassword(String currentSection, String hash) {
		ObjectNode node = parseOrEmpty(currentSection);
		node.put("algorithm", "bcrypt");
		node.put("hash", hash == null ? "" : hash);
		return node.toString();
	}

	/**
	 * The current section as an object node; a blank/unreadable one becomes an empty
	 * object.
	 */
	private ObjectNode parseOrEmpty(String section) {
		if (section != null && !section.isBlank()) {
			try {
				JsonNode node = objectMapper.readTree(section);
				if (node instanceof ObjectNode objectNode) {
					return objectNode;
				}
			}
			catch (Exception e) {
				log.warn("Stored person password section is unreadable; rebuilding it: {}", e.getMessage());
			}
		}
		return objectMapper.createObjectNode();
	}

}
