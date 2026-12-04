package com.homework.security;

import com.homework.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * JWT token service: generates signed tokens for authenticated users and validates/parses
 * incoming tokens.
 *
 * <p>
 * Configuration is bound from {@code app.jwt.*} properties via {@link JwtProperties}.
 */
@Service
public class JwtService {

	private final long expirationMillis;

	private final SecretKey key;

	public JwtService(JwtProperties jwtProperties) {
		this.key = Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
		this.expirationMillis = TimeUnit.HOURS.toMillis(jwtProperties.getExpirationHours());
	}

	/** Generates a signed token embedding the user id and username. */
	public String generateToken(Long userId, String username) {
		Date now = new Date();
		return Jwts.builder()
			.subject(username)
			.claim("userId", userId)
			.issuedAt(now)
			.expiration(new Date(now.getTime() + expirationMillis))
			.signWith(key)
			.compact();
	}

	/**
	 * Parses and validates a token, returning its claims.
	 * @throws JwtException if the token is malformed, has a bad signature, or is expired.
	 */
	public Claims parseClaims(String token) {
		return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
	}

}
