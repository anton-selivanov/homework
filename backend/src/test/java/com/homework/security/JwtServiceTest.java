package com.homework.security;

import com.homework.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Round-trip tests for {@link JwtService}: generated tokens must parse back to the same
 * claims, and garbage tokens must be rejected.
 */
class JwtServiceTest {

	private static final String SECRET = "test-secret-key-long-enough-for-hs256-signing";

	private JwtService service;

	@BeforeEach
	void setUp() {
		service = new JwtService(jwtProperties(24));
	}

	private static JwtProperties jwtProperties(long expirationHours) {
		JwtProperties props = new JwtProperties();
		props.setSecret(SECRET);
		props.setExpirationHours(expirationHours);
		return props;
	}

	@Test
	void generateThenParseRoundTrips() {
		String token = service.generateToken(7L, "Carol");

		Claims claims = service.parseClaims(token);
		assertEquals("Carol", claims.getSubject());
		assertEquals(7L, claims.get("userId", Long.class));
		assertTrue(claims.getExpiration().after(new Date()));
	}

	@Test
	void rejectsGarbageTokens() {
		assertThrows(JwtException.class, () -> service.parseClaims("not-a-jwt"));
		assertThrows(IllegalArgumentException.class, () -> service.parseClaims(""));
	}

	@Test
	void tokenWithZeroLifetimeIsExpired() {
		JwtService zeroTtl = new JwtService(jwtProperties(0));
		String token = zeroTtl.generateToken(1L, "alice");
		assertThrows(JwtException.class, () -> zeroTtl.parseClaims(token));
	}

}
