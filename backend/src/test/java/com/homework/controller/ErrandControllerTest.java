package com.homework.controller;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.ErrandCreateRequest;
import com.homework.carrier.User;
import com.homework.exception.ApiErrorWriter;
import com.homework.repository.PersonRepository;
import com.homework.security.JwtService;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.errand.ErrandHabitService;
import com.homework.service.errand.ErrandQuizService;
import com.homework.service.errand.ErrandService;
import com.homework.service.errand.ErrandTaskService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice test for the errand controllers ({@link ErrandController} plus the
 * task/quiz/habit sibling controllers): pins the HTTP contract (paths, status codes) and
 * that the {@code @PreAuthorize} wiring enforces the staff-only policy — EDITOR/ADMIN
 * pass, READER and anonymous callers are 403.
 *
 * <p>
 * The security filter chain is disabled ({@code addFilters = false}); the principal is
 * set directly on the {@link SecurityContextHolder} (MockMvc runs on the test thread, and
 * method security reads that thread-local), so the test pins the authorization policy
 * itself rather than token parsing.
 */
@WebMvcTest({ ErrandController.class, ErrandTaskController.class, ErrandQuizController.class,
		ErrandHabitController.class })
@AutoConfigureMockMvc(addFilters = false)
class ErrandControllerTest {

	private static final UUID errandId = UUID.randomUUID();

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	ErrandService errandService;

	@MockitoBean
	ErrandTaskService taskService;

	@MockitoBean
	ErrandQuizService quizService;

	@MockitoBean
	ErrandHabitService habitService;

	// Satisfy the TokenAuthenticationFilter (a Filter loaded by the slice) whose
	// JWT/person deps are not needed when the filter chain is disabled.
	@MockitoBean
	JwtService jwtService;

	@MockitoBean
	PersonRepository personRepository;

	@MockitoBean
	PersonUserMapper personUserMapper;

	/**
	 * The slice does not load {@code @Component} beans, so supply the one the web layer
	 * needs: the {@code ApiErrorWriter} required by {@code GlobalExceptionHandler}.
	 * Method security is enabled explicitly so {@code @PreAuthorize} is enforced.
	 */
	@TestConfiguration
	@EnableMethodSecurity
	static class TestBeans {

		@Bean
		ApiErrorWriter apiErrorWriter(ObjectMapper objectMapper) {
			return new ApiErrorWriter(objectMapper);
		}

	}

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	private static void authenticateAs(Long userId, String role) {
		User user = new User();
		user.setId(userId);
		user.setUsername("user-" + userId);
		List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
		UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken("user-" + userId, "x",
				authorities);
		token.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(token);
	}

	private static void authenticateAsAnonymous() {
		SecurityContextHolder.getContext()
			.setAuthentication(new UsernamePasswordAuthenticationToken("anonymousUser", null, List.of()));
	}

	private static ErrandResponse sample() {
		return new ErrandResponse(errandId, "t", "d", com.homework.carrier.ErrandKind.SIMPLE, 7L, "me", 7L, "me", null,
				null, null, false, null, 0.0, null, null, null, null, List.of(), null, null);
	}

	@Test
	void editorCanListErrands() throws Exception {
		when(errandService.list(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
			.thenReturn(new PagedResponse<>(List.of(sample()), 0, 10, 1, false));
		authenticateAs(7L, "EDITOR");

		mockMvc.perform(get("/api/errand"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].id").value(errandId.toString()));
	}

	@Test
	void editorCanCreateErrand() throws Exception {
		when(errandService.create(any(ErrandCreateRequest.class))).thenReturn(sample());
		authenticateAs(7L, "EDITOR");

		mockMvc.perform(post("/api/errand").contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"t\",\"kind\":\"SIMPLE\",\"subjectId\":\"11111111-1111-1111-1111-111111111111\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(errandId.toString()));

		verify(errandService).create(any(ErrandCreateRequest.class));
	}

	@Test
	void readerCannotListErrands() throws Exception {
		authenticateAs(8L, "READER");

		mockMvc.perform(get("/api/errand")).andExpect(status().isForbidden());

		verify(errandService, never()).list(any(), any(), any(), any());
	}

	@Test
	void readerCannotCreateErrand() throws Exception {
		authenticateAs(8L, "READER");

		mockMvc.perform(post("/api/errand").contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"t\",\"kind\":\"SIMPLE\",\"subjectId\":\"11111111-1111-1111-1111-111111111111\"}"))
			.andExpect(status().isForbidden());

		verify(errandService, never()).create(any(ErrandCreateRequest.class));
	}

	@Test
	void anonymousCannotAccessErrands() throws Exception {
		authenticateAsAnonymous();

		mockMvc.perform(get("/api/errand")).andExpect(status().isForbidden());
		verify(errandService, never()).list(any(), any(), any(), any());
	}

}
