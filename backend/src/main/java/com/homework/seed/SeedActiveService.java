package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.UserSettings;
import com.homework.entity.Person;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.PersonRepository;
import com.homework.security.CurrentUser;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.account.PersonWrites;
import com.homework.service.account.UserSettingsReader;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.util.Json;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The admin's "active editable seeder" — the single seeder currently being built /
 * modified (the target of the detail-page 🌱 capture toggles). Only one at a time;
 * setting a new one replaces the previous (a blank value clears it).
 *
 * <p>
 * Persisted in the current user's {@code person.settings} blob (the
 * {@code activeSeederId} field, see {@link UserSettings}) — the admin is the current
 * user, and this is the same table the personal settings use, per the admin's choice. It
 * is written only by this surface (the ADMIN-only {@code /api/seed/active} endpoint) and
 * preserved, not clobbered, by a personal-settings save.
 */
@Service
public class SeedActiveService {

	private final PersonRepository personRepository;

	private final PersonUserMapper personUserMapper;

	private final UserSettingsReader settingsReader;

	private final PersonWrites personWrites;

	private final ObjectMapper objectMapper;

	private final SeedPackagesStore seedPackagesStore;

	private final AuditService auditService;

	public SeedActiveService(PersonRepository personRepository, PersonUserMapper personUserMapper,
			UserSettingsReader settingsReader, PersonWrites personWrites, ObjectMapper objectMapper,
			SeedPackagesStore seedPackagesStore, AuditService auditService) {
		this.personRepository = personRepository;
		this.personUserMapper = personUserMapper;
		this.settingsReader = settingsReader;
		this.personWrites = personWrites;
		this.objectMapper = objectMapper;
		this.seedPackagesStore = seedPackagesStore;
		this.auditService = auditService;
	}

	/**
	 * The current user's active editable seeder id, or {@code null} when none is set.
	 */
	@Transactional(readOnly = true)
	public String getActiveSeederId() {
		User user = CurrentUser.current();
		UserSettings settings = settingsReader.read(user);
		return settings != null ? settings.activeSeederId() : null;
	}

	/**
	 * Sets (or clears, when {@code id} is blank) the current user's active editable
	 * seeder. A non-blank id must name an existing seeder (404 otherwise). Only one
	 * seeder is active at a time — the value simply replaces the previous.
	 * @return the id now active ({@code null} when cleared).
	 */
	@Transactional
	public String setActiveSeederId(String id) {
		User user = CurrentUser.current();
		String target = (id == null || id.isBlank()) ? null : id.trim();
		if (target != null) {
			seedPackagesStore.get(target); // 404 when it is not a seeder file
		}
		Person person = personRepository.findById(user.getId())
			.orElseThrow(() -> new ResourceNotFoundException("User not found: " + user.getId()));
		User account = personUserMapper.toUser(person);
		UserSettings updated = withActiveSeederId(settingsReader.read(account), target);
		account.setSettings(Json.serialize(objectMapper, updated));
		personWrites.updateSettingsSection(person, account);
		auditService.log(user, AuditAction.SEED_ACTIVE, "Active editable seeder set to: " + target);
		return target;
	}

	/**
	 * The same settings blob with only the {@code activeSeederId} replaced (a null blob
	 * becomes one carrying just the active id).
	 */
	private UserSettings withActiveSeederId(UserSettings current, String activeSeederId) {
		if (current == null) {
			return new UserSettings(null, null, null, null, null, null, List.of(), null, activeSeederId);
		}
		return new UserSettings(current.defaultSubjectId(), current.layoutMode(), current.layoutColumns(),
				current.showErrandReports(), current.pageSize(), current.favouritePostsEnabled(),
				current.favouriteIds(), current.nameDisplay(), activeSeederId);
	}

}
