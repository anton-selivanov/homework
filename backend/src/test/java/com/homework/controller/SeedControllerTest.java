package com.homework.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.User;
import com.homework.dto.seed.SeedResult;
import com.homework.exception.ApiErrorWriter;
import com.homework.repository.PersonRepository;
import com.homework.security.JwtService;
import com.homework.dto.seed.SeedMembers;
import com.homework.seed.SeedActiveService;
import com.homework.seed.SeedAdminService;
import com.homework.seed.SeedCaptureService;
import com.homework.seed.SeedData;
import com.homework.seed.SeedPackage;
import com.homework.seed.SeedPackagesStore;
import com.homework.seed.SeedService;
import com.homework.service.account.PersonUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice test for {@link SeedController}: guards the HTTP contract and — importantly —
 * that the {@code @PreAuthorize} SpEL wiring pins the admin-only matrix (ADMIN may list /
 * run the seeders; EDITOR and an anonymous principal are rejected and the service is
 * never reached).
 *
 * <p>
 * Same convention as {@code PostControllerTest}: the filter chain is disabled
 * ({@code addFilters = false}) and the principal is set on the
 * {@link SecurityContextHolder} directly, so the tests pin the authorization policy
 * itself rather than token parsing.
 */
@WebMvcTest(SeedController.class)
@AutoConfigureMockMvc(addFilters = false)
class SeedControllerTest {

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	SeedService seedService;

	@MockitoBean
	SeedPackagesStore seedPackagesStore;

	@MockitoBean
	SeedActiveService seedActiveService;

	@MockitoBean
	SeedAdminService seedAdminService;

	@MockitoBean
	SeedCaptureService seedCaptureService;

	// Satisfy the TokenAuthenticationFilter (a Filter, loaded by the slice) whose
	// JWT/user deps are not needed when the filter chain is disabled.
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

	/**
	 * Sets the current principal. {@code hasRole(...)} in the SpEL reads the authorities
	 * (e.g. {@code ROLE_ADMIN}) on the token, which are set here.
	 */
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

	/**
	 * A principal with no roles and no user entity — simulates an unprivileged caller.
	 */
	private static void authenticateAsAnonymous() {
		SecurityContextHolder.getContext()
			.setAuthentication(new UsernamePasswordAuthenticationToken("anonymousUser", null, List.of()));
	}

	@Test
	void adminCanListAndRunSeeders() throws Exception {
		SeedPackage seeder = new SeedPackage("a", "A", "d", null);
		when(seedPackagesStore.list()).thenReturn(List.of(seeder));
		when(seedPackagesStore.get("a")).thenReturn(seeder);
		when(seedService.run(seeder, null)).thenReturn(new SeedResult("seed", 2));
		authenticateAs(1L, "ADMIN");

		mockMvc.perform(get("/api/seed/packages"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value("a"))
			.andExpect(jsonPath("$[0].seededRows").value(0));

		mockMvc.perform(post("/api/seed/packages/a/run"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.operation").value("seed"));

		verify(seedService).run(seeder, null);
	}

	@Test
	void editorCannotListOrRunSeeders() throws Exception {
		authenticateAs(2L, "EDITOR");

		mockMvc.perform(get("/api/seed/packages")).andExpect(status().isForbidden());
		mockMvc.perform(post("/api/seed/packages/a/run")).andExpect(status().isForbidden());

		verify(seedService, never()).run(any(SeedPackage.class), any());
	}

	@Test
	void anonymousPrincipalCannotListOrRunSeeders() throws Exception {
		authenticateAsAnonymous();

		mockMvc.perform(get("/api/seed/packages")).andExpect(status().isForbidden());
		mockMvc.perform(post("/api/seed/packages/a/run")).andExpect(status().isForbidden());

		verify(seedService, never()).run(any(SeedPackage.class), any());
	}

	@Test
	void adminCanGetAndSetActiveSeeder() throws Exception {
		when(seedActiveService.getActiveSeederId()).thenReturn("quizzes");
		when(seedPackagesStore.get("quizzes")).thenReturn(new SeedPackage("quizzes", "Quiz pools", "d", null));
		when(seedPackagesStore.get("guide")).thenReturn(new SeedPackage("guide", "Guide", "d", null));
		when(seedActiveService.setActiveSeederId("guide")).thenReturn("guide");
		authenticateAs(1L, "ADMIN");

		mockMvc.perform(get("/api/seed/active"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("quizzes"));

		mockMvc.perform(put("/api/seed/active").contentType("application/json").content("{\"id\":\"guide\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("guide"));

		verify(seedActiveService).setActiveSeederId("guide");
	}

	@Test
	void editorCannotReadOrSetActiveSeeder() throws Exception {
		authenticateAs(2L, "EDITOR");

		mockMvc.perform(get("/api/seed/active")).andExpect(status().isForbidden());
		mockMvc.perform(put("/api/seed/active").contentType("application/json").content("{\"id\":\"guide\"}"))
			.andExpect(status().isForbidden());

		verify(seedActiveService, never()).setActiveSeederId(any());
	}

	@Test
	void listShowsEntityCountAndActiveFlag() throws Exception {
		SeedData data = new SeedData(null, null, List.of(new SeedData.PostSeed("p", "c", "s", "u")), null, null, null,
				null, null);
		SeedPackage seeder = new SeedPackage("quizzes", "Quiz pools", "d", data);
		when(seedPackagesStore.list()).thenReturn(List.of(seeder));
		when(seedActiveService.getActiveSeederId()).thenReturn("quizzes");
		authenticateAs(1L, "ADMIN");

		mockMvc.perform(get("/api/seed/packages"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].entityCount").value(1))
			.andExpect(jsonPath("$[0].active").value(true));
	}

	@Test
	void adminCanCopyAndRenameASeeder() throws Exception {
		when(seedAdminService.copy("quizzes"))
			.thenReturn(new SeedPackage("quizzes-copy", "Quiz pools copy", "d", null));
		when(seedAdminService.rename("quizzes", "Renamed"))
			.thenReturn(new SeedPackage("quizzes", "Renamed", "d", null));
		authenticateAs(1L, "ADMIN");

		mockMvc.perform(post("/api/seed/packages/quizzes/copy"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("quizzes-copy"));
		verify(seedAdminService).copy("quizzes");

		mockMvc
			.perform(put("/api/seed/packages/quizzes/rename").contentType("application/json")
				.content("{\"name\":\"Renamed\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Renamed"));
		verify(seedAdminService).rename("quizzes", "Renamed");
	}

	@Test
	void adminCanCreateAndDeleteASeeder() throws Exception {
		when(seedAdminService.create("My seeder", null, null))
			.thenReturn(new SeedPackage("seeder", "My seeder", null, null));
		authenticateAs(1L, "ADMIN");

		mockMvc
			.perform(post("/api/seed/packages/new").contentType("application/json").content("{\"name\":\"My seeder\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("My seeder"));
		verify(seedAdminService).create("My seeder", null, null);

		mockMvc.perform(delete("/api/seed/packages/quizzes")).andExpect(status().isNoContent());
		verify(seedAdminService).delete("quizzes");
	}

	@Test
	void adminCanToggleAndListSeedMembers() throws Exception {
		SeedPackage pkg = new SeedPackage("quizzes", "Quiz pools", "d", null);
		SeedMembers members = new SeedMembers(List.of("Math"), List.of(), List.of("p1"), List.of(), List.of(),
				List.of());
		when(seedCaptureService.add("quizzes", "post", "1111", "My Post")).thenReturn(pkg);
		when(seedCaptureService.members("quizzes")).thenReturn(members);
		authenticateAs(1L, "ADMIN");

		mockMvc
			.perform(post("/api/seed/packages/quizzes/toggle").contentType("application/json")
				.content("{\"kind\":\"post\",\"id\":\"1111\",\"name\":\"My Post\",\"add\":true}"))
			.andExpect(status().isOk());
		verify(seedCaptureService).add("quizzes", "post", "1111", "My Post");

		mockMvc.perform(get("/api/seed/packages/quizzes/members"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.subjects[0]").value("Math"));
		verify(seedCaptureService).members("quizzes");
	}

}
