package com.homework.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Binds the {@code app.cors.*} properties, consumed by {@code SecurityConfig} to build
 * the CORS allow-list.
 */
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {

	/** Allowed CORS origin patterns (comma-separated in properties). */
	private List<String> allowedOrigins = List.of();

	public List<String> getAllowedOrigins() {
		return allowedOrigins;
	}

	public void setAllowedOrigins(List<String> allowedOrigins) {
		this.allowedOrigins = allowedOrigins;
	}

}
