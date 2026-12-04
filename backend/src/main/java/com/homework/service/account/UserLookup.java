package com.homework.service.account;

import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.security.CurrentUser;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Shared user-resolution helpers used by services that need to resolve user ids to
 * display names (post author, errand owner/assignee). Centralizing this in one place
 * keeps the "load a batch of users and project to a name map" pattern written once, not
 * duplicated in every enrichment path. The rows are the {@code person} rows, materialized
 * into the in-memory account shape by the shared {@link PersonUserMapper}.
 */
@Component
public class UserLookup {

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	private final NameResolver nameResolver;

	public UserLookup(PersonRepository personRepository, PersonUserMapper mapper, NameResolver nameResolver) {
		this.personRepository = personRepository;
		this.mapper = mapper;
		this.nameResolver = nameResolver;
	}

	/**
	 * Loads a map of the given user ids to the display name <em>the current viewer</em>
	 * should see (ids not found are omitted). Resolution is viewer-aware — readers see
	 * the nickname (falling back to the username), staff see their own preference — via
	 * {@link NameResolver}. Returns an empty map when no valid ids are given.
	 */
	public Map<Long, String> namesFor(List<Long> ids) {
		if (ids == null || ids.isEmpty()) {
			return Map.of();
		}
		List<Long> valid = ids.stream().filter(Objects::nonNull).toList();
		if (valid.isEmpty()) {
			return Map.of();
		}
		User viewer = CurrentUser.currentOrNull();
		return personRepository.findAllById(valid)
			.stream()
			.map(mapper::toUser)
			.filter(Objects::nonNull)
			.collect(Collectors.toMap(User::getId, u -> nameResolver.displayName(u, viewer)));
	}

}
