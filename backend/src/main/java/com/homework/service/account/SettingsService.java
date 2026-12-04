package com.homework.service.account;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.SettingsResponse;
import com.homework.dto.account.UserSettings;
import com.homework.dto.account.UserSettingsRequest;
import com.homework.entity.Person;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.PersonRepository;
import com.homework.security.CurrentUser;
import com.homework.util.Json;
import com.homework.util.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The current user's personal settings (stored as JSON in {@code person.settings}): the
 * default subject filter and the posts-page layout default.
 *
 * <p>
 * A {@code null} stored value means "no settings saved yet" — the frontend falls back to
 * its built-in defaults until the first save.
 */
@Service
public class SettingsService {

	private final PersonRepository personRepository;

	private final SubjectAccess subjectAccess;

	private final ObjectMapper objectMapper;

	private final UserSettingsReader settingsReader;

	private final AuditService auditService;

	private final PersonWrites personWrites;

	private final PersonUserMapper personUserMapper;

	public SettingsService(PersonRepository personRepository, SubjectAccess subjectAccess, ObjectMapper objectMapper,
			UserSettingsReader settingsReader, AuditService auditService, PersonWrites personWrites,
			PersonUserMapper personUserMapper) {
		this.personRepository = personRepository;
		this.subjectAccess = subjectAccess;
		this.objectMapper = objectMapper;
		this.settingsReader = settingsReader;
		this.auditService = auditService;
		this.personWrites = personWrites;
		this.personUserMapper = personUserMapper;
	}

	/**
	 * Returns the current user's parent flag, nickname, and stored settings (or
	 * {@code null}).
	 */
	@Transactional(readOnly = true)
	public SettingsResponse getSettings() {
		User user = CurrentUser.current();
		return new SettingsResponse(Boolean.TRUE.equals(user.getParent()), user.getNickname(),
				settingsReader.read(user));
	}

	/**
	 * Replaces the current user's settings with the request values. A parent subject as
	 * default is rejected for kids (403).
	 */
	@Transactional
	public SettingsResponse updateSettings(UserSettingsRequest request) {
		User user = CurrentUser.current();
		subjectAccess.assertSubjectVisible(request.defaultSubjectId());

		// The deprecated layoutMode ("single" | "two") is accepted for old clients but
		// never stored: new blobs carry layoutColumns and layoutMode is null. The
		// consolidated starred list (favouriteIds) is the single source of truth for
		// favourites.
		List<UUID> favouriteIds = request.favouriteIds() != null ? request.favouriteIds() : List.of();
		// Items per page is an editors-only setting: readers are always the app
		// default (the UI hides the control; this pins it server-side too).
		Integer pageSize = request.pageSize();
		if (Role.READER.equals(user.getRole())) {
			pageSize = Paging.DEFAULT_SIZE;
		}
		// The admin's active-editable seeder is owned by the seed surface, not this
		// request — preserve whatever is already stored so a personal-settings save
		// never clobbers it.
		UserSettings current = settingsReader.read(user);
		String activeSeederId = current != null ? current.activeSeederId() : null;
		UserSettings settings = new UserSettings(request.defaultSubjectId(), null, request.layoutColumns(),
				request.showErrandReports(), pageSize, request.favouritePostsEnabled(), favouriteIds,
				request.nameDisplay(), activeSeederId);
		Person person = personRepository.findById(user.getId())

			.orElseThrow(() -> new ResourceNotFoundException("User not found: " + user.getId()));
		User account = personUserMapper.toUser(person);
		account.setSettings(Json.serialize(objectMapper, settings));

		// The user's own nickname lives on the account (not the settings blob) — it is
		// the name readers see in place of the username. Updated only when present; a
		// blank value clears it (mirrors the admin user-update convention).
		if (request.nickname() != null) {
			account.setNickname(request.nickname().isBlank() ? null : request.nickname().trim());
		}
		personWrites.updateSettingsSection(person, account);
		auditService.log(user, AuditAction.SETTINGS_UPDATE,
				"Settings updated: defaultSubjectId=" + settings.defaultSubjectId() + " layoutColumns="
						+ settings.layoutColumns() + " showErrandReports=" + settings.showErrandReports() + " pageSize="
						+ settings.pageSize() + " favouritePostsEnabled=" + settings.favouritePostsEnabled()
						+ " favouriteCount=" + favouriteIds.size() + " nameDisplay=" + settings.nameDisplay()
						+ " nickname=" + account.getNickname());
		return new SettingsResponse(Boolean.TRUE.equals(user.getParent()), account.getNickname(), settings);
	}

}
