package com.homework.controller;

import com.homework.dto.post.PostCreateRequest;
import com.homework.dto.post.PostResponse;
import com.homework.dto.post.PostUpdateRequest;
import com.homework.carrier.User;
import com.homework.exception.ApiErrorWriter;
import com.homework.repository.PersonRepository;
import com.homework.security.JwtService;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.post.PostListOptions;
import com.homework.service.post.PostService;
import com.homework.util.Paging;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice test for {@link PostController}: guards the HTTP contract (paths, status codes,
 * JSON shape) and — importantly — that the {@code @PreAuthorize} SpEL wiring actually
 * enforces the role matrix (EDITOR/ADMIN may write, READER is strictly read-only).
 *
 * <p>
 * The Spring Security filter chain is disabled ({@code addFilters = false}); the
 * principal is set directly on the {@link SecurityContextHolder} (MockMvc runs on the
 * test thread, and method security reads that thread-local), so the tests pin the
 * authorization policy itself rather than token parsing.
 */
@WebMvcTest(PostController.class)
@AutoConfigureMockMvc(addFilters = false)
class PostControllerTest {

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	PostService postService;

	private static final UUID postId = UUID.randomUUID();

	private static final UUID subjectId = UUID.randomUUID();

	private static final UUID targetPostId = UUID.randomUUID();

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
	 * Sets the current principal. {@code hasAnyRole(...)} in the SpEL reads the
	 * authorities (e.g. {@code ROLE_EDITOR}) on the token, which are set here.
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

	private static PostResponse sample() {
		return new PostResponse(postId, "t", "t", "c", subjectId, "Math", 7L, "carol", null, null, false, false, null,
				null, List.of());
	}

	@Test
	void editorCanCreatePost() throws Exception {
		when(postService.createPost(any(PostCreateRequest.class))).thenReturn(sample());
		authenticateAs(7L, "EDITOR");

		mockMvc
			.perform(post("/api/post").contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"t\",\"content\":\"c\",\"subjectId\":\"11111111-1111-1111-1111-111111111111\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(postId.toString()));

		verify(postService).createPost(any(PostCreateRequest.class));
	}

	@Test
	void readerCannotCreatePost() throws Exception {
		authenticateAs(8L, "READER");

		mockMvc
			.perform(post("/api/post").contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"t\",\"content\":\"c\",\"subjectId\":\"11111111-1111-1111-1111-111111111111\"}"))
			.andExpect(status().isForbidden());

		verify(postService, never()).createPost(any(PostCreateRequest.class));
	}

	@Test
	void readerCanReadAllPosts() throws Exception {
		when(postService.getAllPosts(any(PostListOptions.class), anyInt(), anyInt()))
			.thenReturn(Paging.page(List.of(sample()), 0, 10));
		authenticateAs(8L, "READER");

		mockMvc.perform(get("/api/post"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].id").value(postId.toString()));
	}

	@Test
	void editorCanUpdateAnyPost() throws Exception {
		when(postService.updatePost(eq(targetPostId), any(PostUpdateRequest.class))).thenReturn(sample());
		authenticateAs(7L, "EDITOR");

		mockMvc
			.perform(put("/api/post/" + targetPostId).contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"new\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(postId.toString()));

		verify(postService).updatePost(eq(targetPostId), any(PostUpdateRequest.class));
	}

	@Test
	void readerCannotUpdateAnyPost() throws Exception {
		authenticateAs(8L, "READER");

		mockMvc
			.perform(put("/api/post/" + targetPostId).contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"new\"}"))
			.andExpect(status().isForbidden());

		verify(postService, never()).updatePost(eq(targetPostId), any(PostUpdateRequest.class));
	}

	@Test
	void anonymousPrincipalCannotCreatePost() throws Exception {
		authenticateAsAnonymous();

		mockMvc
			.perform(post("/api/post").contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"t\",\"content\":\"c\",\"subjectId\":\"11111111-1111-1111-1111-111111111111\"}"))
			.andExpect(status().isForbidden());

		verify(postService, never()).createPost(any(PostCreateRequest.class));
	}

}
