package com.homework.config;

import com.homework.exception.ApiErrorWriter;
import com.homework.security.TokenAuthenticationFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;

/**
 * Stateless JWT security chain.
 *
 * <p>
 * Public by design: login, static uploads, and the API docs. Everything else requires a
 * valid JWT ({@link TokenAuthenticationFilter}); individual write endpoints are
 * additionally constrained by {@code @PreAuthorize}. 401/403 responses raised by the
 * filter chain (as opposed to {@code @PreAuthorize} failures, which are handled by the
 * global exception handler) get the standard JSON error payload via
 * {@link ApiErrorWriter}, the same owner of the error contract as
 * {@code GlobalExceptionHandler}.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties({ StorageProperties.class, CorsProperties.class, JwtProperties.class })
public class SecurityConfig {

	private final CorsProperties corsProperties;

	private final ApiErrorWriter apiErrorWriter;

	/**
	 * Public prefix that serves uploaded media (e.g. {@code /uploads/**}), from the
	 * explicit {@code app.storage.public-prefix} property, so the serving path and the
	 * permit/CORS allow-list can never drift apart.
	 */
	private final String publicMediaPath;

	public SecurityConfig(CorsProperties corsProperties, ApiErrorWriter apiErrorWriter,
			StorageProperties storageProperties) {
		this.corsProperties = corsProperties;
		this.apiErrorWriter = apiErrorWriter;
		this.publicMediaPath = storageProperties.getPublicPrefix();
	}

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http, TokenAuthenticationFilter tokenAuthenticationFilter)
			throws Exception {
		http.csrf(csrf -> csrf.disable())
			.cors(cors -> cors.configurationSource(corsConfigurationBean()))
			// Allow the app's own page (same origin) to embed uploaded media in an
			// <iframe> — e.g. the inline PDF viewer. Spring Security's default is
			// X-Frame-Options: DENY, which blocks that; SAMEORIGIN still blocks
			// cross-origin framing (clickjacking).
			.headers(headers -> headers.frameOptions(frameOptions -> frameOptions.sameOrigin()))
			.addFilterBefore(tokenAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.exceptionHandling(handling -> handling
				.authenticationEntryPoint((request, response, ex) -> apiErrorWriter.write(response,
						HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Not authenticated"))
				.accessDeniedHandler((request, response, ex) -> apiErrorWriter.write(response, HttpStatus.FORBIDDEN,
						"FORBIDDEN", "You do not have permission to perform this action.")))
			.authorizeHttpRequests(auth -> auth
				// Public by design: login, uploaded media, and the API docs.
				.requestMatchers("/api/auth/login", publicMediaPath, "/swagger-ui/**", "/v3/api-docs/**")
				.permitAll()
				// Admin endpoints
				.requestMatchers("/api/auth/admin/**")
				.hasRole("ADMIN")
				// Everything else requires a valid JWT; individual write
				// endpoints are additionally constrained by @PreAuthorize.
				.anyRequest()
				.authenticated());

		return http.build();
	}

	@Bean
	public CorsConfigurationSource corsConfigurationBean() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOriginPatterns(corsProperties.getAllowedOrigins());
		config.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(Arrays.asList("*"));
		config.setAllowCredentials(true);
		config.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", config);
		source.registerCorsConfiguration(publicMediaPath, config);
		return source;
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}
