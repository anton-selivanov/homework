package com.homework.security;

import com.homework.entity.Person;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Extracts the JWT from the Authorization header, validates it once, resolves the
 * account's identity from the {@code person} table (auth on person), and populates the
 * SecurityContext for the request.
 *
 * <p>
 * The identity is materialized into the in-memory {@code User} shape (via
 * {@link PersonUserMapper}) so the service layer's {@code CurrentUser} contract is
 * unchanged. {@code permissions.role} / {@code permissions.active} from the person row
 * are the source of the granted authority and the active gate.
 *
 * <p>
 * The authenticated user entity is stored as the authentication "details", so services
 * can resolve the current user via {@code SecurityContextHolder}. Requests without a
 * valid token simply remain anonymous.
 */
@Component
public class TokenAuthenticationFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(TokenAuthenticationFilter.class);

	private static final String AUTH_HEADER = "Authorization";

	private static final String BEARER_PREFIX = "Bearer ";

	private final JwtService jwtService;

	private final PersonRepository personRepository;

	private final PersonUserMapper personUserMapper;

	public TokenAuthenticationFilter(JwtService jwtService, PersonRepository personRepository,
			PersonUserMapper personUserMapper) {
		this.jwtService = jwtService;
		this.personRepository = personRepository;
		this.personUserMapper = personUserMapper;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String header = request.getHeader(AUTH_HEADER);
		if (header == null || !header.startsWith(BEARER_PREFIX)) {
			filterChain.doFilter(request, response);
			return;
		}

		String token = header.substring(BEARER_PREFIX.length());

		Claims claims;
		try {
			claims = jwtService.parseClaims(token);
		}
		catch (Exception e) {
			log.warn("Rejected invalid JWT: {}", e.getMessage());
			filterChain.doFilter(request, response);
			return;
		}

		Person person = claims.get("userId", Long.class) != null
				? personRepository.findById(claims.get("userId", Long.class)).orElse(null) : null;
		if (person == null) {
			log.warn("JWT references a person that no longer exists");
			filterChain.doFilter(request, response);
			return;
		}

		User user = personUserMapper.toUser(person);
		if (user == null || user.getRole() == null) {
			// Failing open with an implicit role would grant authentication — never do
			// that.
			log.warn("Person id={} has no resolvable identity or role; refusing to authenticate", person.getId());
			filterChain.doFilter(request, response);
			return;
		}

		if (!Boolean.TRUE.equals(user.getActive())) {
			log.warn("Refusing to authenticate inactive person id={}", person.getId());
			filterChain.doFilter(request, response);
			return;
		}

		UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(user.getUsername(),
				null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
		authentication.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(authentication);

		filterChain.doFilter(request, response);
	}

}
