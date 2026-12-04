package com.homework.service.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.audit.AuditLogResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.entity.Person;
import com.homework.entity.Record;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.repository.PersonRepository;
import com.homework.repository.RecordRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.record.AuditRecordWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * The record-primary audit trail (refactor plan 6.1 slice 8): every {@code log} call
 * records one append-only record — the actor resolved from the security context for the
 * context-free overload, taken explicitly for the user-scoped overload, and null for a
 * system event — and the admin list reads the record rows back (the event as the action,
 * the actor edge's account as username/role, the shared note shape as details).
 */
class AuditServiceTest {

	private static final UUID FIRST = UUID.fromString("11111111-1111-1111-1111-111111111111");

	private static final UUID SECOND = UUID.fromString("22222222-2222-2222-2222-222222222222");

	private static final UUID THIRD = UUID.fromString("33333333-3333-3333-3333-333333333333");

	private final RecordRepository recordRepository = mock(RecordRepository.class);

	private final PersonRepository personRepository = mock(PersonRepository.class);

	private final PersonUserMapper personUserMapper = new PersonUserMapper(new ObjectMapper());

	private final AuditRecordWriter recordWriter = mock(AuditRecordWriter.class);

	private final AuditService auditService = new AuditService(recordWriter, recordRepository, personRepository,
			personUserMapper);

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private User user(long id) {
		User u = new User();
		u.setId(id);
		u.setUsername("Carol");
		u.setRole(Role.EDITOR);
		return u;
	}

	private void authenticateAs(long id) {
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null,
				List.of(new SimpleGrantedAuthority("ROLE_EDITOR")));
		auth.setDetails(user(id));
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	@Test
	void logResolvesTheAuthenticatedActor() {
		authenticateAs(7L);

		auditService.log("SOME_ACTION", "some details");

		verify(recordWriter).recordAudit("SOME_ACTION", 7L, "some details");
	}

	@Test
	void logLeavesTheActorNullWhenNotAuthenticated() {
		auditService.log("LOGIN_FAIL", "unknown user");

		verify(recordWriter).recordAudit("LOGIN_FAIL", null, "unknown user");
	}

	@Test
	void logForASpecificUser() {
		auditService.log(user(9L), "ADMIN_RESET", "reset password");

		verify(recordWriter).recordAudit("ADMIN_RESET", 9L, "reset password");
	}

	@Test
	void logForNullUserLeavesTheActorNull() {
		auditService.log(null, "LOGIN_FAIL", "ghost");

		verify(recordWriter).recordAudit("LOGIN_FAIL", null, "ghost");
	}

	@Test
	void listMapsRecordRowsWithPagingMetadata() {
		given(recordRepository.findAllByOrderByOccurredDesc()).willReturn(List.of(
				record(FIRST, AuditAction.POST_CREATE, 7L, "{\"note\":\"created post 3\"}",
						Instant.parse("2026-07-20T10:00:00Z")),
				record(SECOND, AuditAction.LOGIN_FAILED, null, null, Instant.parse("2026-07-19T09:00:00Z"))));
		given(personRepository.findAllById(List.of(7L))).willReturn(List.of(person(7L)));

		PagedResponse<AuditLogResponse> result = auditService.list(0, 10, null, null, null, null);

		assertEquals(2, result.total());
		AuditLogResponse first = result.items().get(0);
		assertEquals(FIRST, first.id());
		assertEquals("Carol", first.username());
		assertEquals("EDITOR", first.role());
		assertEquals("POST_CREATE", first.action());
		assertEquals("created post 3", first.details());
		AuditLogResponse second = result.items().get(1);
		assertNull(second.username());
		assertNull(second.role());
		assertEquals("LOGIN_FAILED", second.action());
		assertNull(second.details());
	}

	@Test
	void listFiltersByActionUsernameAndTheDateWindow() {
		given(recordRepository.findAllByOrderByOccurredDesc())
			.willReturn(List.of(record(FIRST, "POST_UPDATE", 7L, null, Instant.parse("2026-07-20T10:00:00Z")),
					record(SECOND, "POST_CREATE", 8L, null, Instant.parse("2026-07-21T10:00:00Z")),
					record(THIRD, "POST_DELETE", null, null, Instant.parse("2026-07-22T10:00:00Z"))));
		given(personRepository.findAllById(org.mockito.ArgumentMatchers.<List<Long>>any()))
			.willReturn(List.of(person(7L), person(8L, "alice", Role.READER)));

		// Action: exact match on the event.
		assertEquals(List.of(SECOND),
				auditService.list(0, 10, "POST_CREATE", null, null, null)
					.items()
					.stream()
					.map(AuditLogResponse::id)
					.toList());
		// Username: case-insensitive substring; the actor-less event never matches.
		assertEquals(List.of(FIRST),
				auditService.list(0, 10, null, "RO", null, null).items().stream().map(AuditLogResponse::id).toList());
		// Date window: inclusive from/to local days (newest first).
		assertEquals(List.of(THIRD, SECOND),
				auditService.list(0, 10, null, null, "2026-07-21", "2026-07-22")
					.items()
					.stream()
					.map(AuditLogResponse::id)
					.toList());
	}

	@Test
	void listRejectsAnInvalidFromDate() {
		assertThrows(BadRequestException.class, () -> auditService.list(0, 10, null, null, "2026-07-2x", null));
	}

	@Test
	void listRejectsAnInvalidToDate() {
		assertThrows(BadRequestException.class, () -> auditService.list(0, 10, null, null, null, "not-a-date"));
	}

	private static Record record(UUID id, String event, Long actor, String details, Instant occurred) {
		Record r = new Record();
		r.setId(id);
		r.setEvent(event);
		r.setActor(actor);
		r.setDetails(details);
		r.setOccurred(occurred);
		return r;
	}

	private static Person person(long id) {
		return person(id, "Carol", Role.EDITOR);
	}

	private static Person person(long id, String login, Role role) {
		Person p = new Person();
		p.setId(id);
		p.setName("{\"login\":\"" + login + "\"}");
		p.setPermissions("{\"role\":\"" + role.name().toLowerCase() + "\",\"active\":true}");
		return p;
	}

}
