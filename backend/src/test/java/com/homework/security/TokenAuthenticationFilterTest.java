package com.homework.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.config.JwtProperties;
import com.homework.entity.Person;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies how {@link TokenAuthenticationFilter} populates (or refuses to populate) the
 * security context from the Authorization header — resolving the identity from the
 * {@code person} table (step 4.1): the authority comes from {@code permissions.role}, the
 * active gate from {@code permissions.active}.
 */
class TokenAuthenticationFilterTest {

	private static final String SECRET = "test-secret-key-long-enough-for-hs256-signing";

	private PersonRepository personRepository;

	private JwtService jwtService;

	private TokenAuthenticationFilter filter;

	private final PersonUserMapper mapper = new PersonUserMapper(new ObjectMapper());

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		jwtService = new JwtService(jwtProperties());
		filter = new TokenAuthenticationFilter(jwtService, personRepository, mapper);
		SecurityContextHolder.clearContext();
	}

	private static JwtProperties jwtProperties() {
		JwtProperties props = new JwtProperties();
		props.setSecret(SECRET);
		props.setExpirationHours(24);
		return props;
	}

	private Authentication runWithToken(String token) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader("Authorization", "Bearer " + token);
		FilterChain chain = (req, res) -> {
		};
		filter.doFilter(request, new MockHttpServletResponse(), chain);
		return SecurityContextHolder.getContext().getAuthentication();
	}

	/**
	 * A person row in the backfill's shape: {@code permissions {role, active, parent}}.
	 */
	private Person person(Long id, String login, String role, boolean active, boolean parent) {
		Person person = new Person();
		person.setId(id);
		person.setName("{\"login\":\"" + login + "\",\"nick\":\"Car\"}");
		person.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$hash\"}");
		person.setPermissions("{\"role\":\"" + role + "\",\"active\":" + active + ",\"parent\":" + parent + "}");
		person.setContacts("{\"email\":\"carol@x.com\"}");
		return person;
	}

	@Test
	void validTokenAuthenticatesWithRoleAndUserDetails() throws Exception {
		Person carol = person(7L, "Carol", "editor", true, false);
		when(personRepository.findById(7L)).thenReturn(Optional.of(carol));
		String token = jwtService.generateToken(7L, "Carol");

		Authentication auth = runWithToken(token);

		assertNotNull(auth);
		assertTrue(auth.isAuthenticated());
		assertEquals("ROLE_EDITOR", auth.getAuthorities().iterator().next().getAuthority());
		assertEquals("Carol", auth.getPrincipal());
		assertNotNull(auth.getDetails());
		assertEquals(7L, ((com.homework.carrier.User) auth.getDetails()).getId());
	}

	@Test
	void garbageTokenLeavesContextUnauthenticated() throws Exception {
		assertNull(runWithToken("not-a-jwt"));
	}

	@Test
	void missingHeaderLeavesContextUnauthenticated() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
		});
		assertNull(SecurityContextHolder.getContext().getAuthentication());
	}

	@Test
	void tokenForMissingPersonIsRejected() throws Exception {
		when(personRepository.findById(99L)).thenReturn(Optional.empty());
		String token = jwtService.generateToken(99L, "ghost");
		assertNull(runWithToken(token));
	}

	@Test
	void tokenForInactivePersonIsRejected() throws Exception {
		Person disabled = person(7L, "Carol", "editor", false, false);
		when(personRepository.findById(7L)).thenReturn(Optional.of(disabled));
		String token = jwtService.generateToken(7L, "Carol");

		assertNull(runWithToken(token));
	}

	@Test
	void tokenForPersonWithoutRoleIsRejected() throws Exception {
		Person noRole = new Person();
		noRole.setId(7L);
		noRole.setName("{\"login\":\"Carol\"}");
		noRole.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$hash\"}");
		noRole.setPermissions("{\"active\":true}");
		when(personRepository.findById(7L)).thenReturn(Optional.of(noRole));
		String token = jwtService.generateToken(7L, "Carol");

		assertNull(runWithToken(token));
	}

	@Test
	void personWithoutLoginIsRejected() throws Exception {
		Person noLogin = new Person();
		noLogin.setId(7L);
		noLogin.setName("{\"nick\":\"NoLogin\"}");
		noLogin.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$hash\"}");
		noLogin.setPermissions("{\"role\":\"admin\",\"active\":true}");
		when(personRepository.findById(7L)).thenReturn(Optional.of(noLogin));
		String token = jwtService.generateToken(7L, "ghost");

		assertNull(runWithToken(token));
	}

}
