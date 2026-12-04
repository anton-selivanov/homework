package com.homework.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code app.jwt.*} properties, consumed by {@code JwtService} to configure
 * token signing and lifetime.
 */
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

	/** HMAC signing secret (min 32 bytes). */
	private String secret;

	/** Token lifetime in hours (default 24). */
	private long expirationHours = 24;

	public String getSecret() {
		return secret;
	}

	public void setSecret(String secret) {
		this.secret = secret;
	}

	public long getExpirationHours() {
		return expirationHours;
	}

	public void setExpirationHours(long expirationHours) {
		this.expirationHours = expirationHours;
	}

}
