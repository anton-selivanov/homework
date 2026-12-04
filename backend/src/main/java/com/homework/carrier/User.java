package com.homework.carrier;

import java.time.Instant;

/**
 * The in-memory account shape — a plain carrier POJO, not a JPA entity: the
 * {@code person} row (see {@code docs/DATA_MODEL.md} §4.1) is the single account source.
 * The security filter and the services consume this shape, materialized from the
 * {@code person} row by {@code PersonUserMapper}; account writes serialize back to the
 * person sections through {@code PersonWrites}.
 *
 * <p>
 * {@code username} is the sign-in handle (unique on the person's {@code name.login});
 * {@code active} gates both login and token authentication. {@code resetToken} /
 * {@code resetTokenExpiry} are reserved for a future self-service password-reset flow
 * (they live in the person's {@code password} section) and are not used by any endpoint
 * today.
 */
public class User {

	private Long id;

	private String username;

	/**
	 * Optional friendly display name shown in place of the {@code username} for reader
	 * viewers (staff can switch back to usernames in their personal settings).
	 * {@code null} when the user has none set — resolution then falls back to the
	 * username.
	 */
	private String nickname;

	private String password;

	private String email;

	private Role role;

	private Boolean active = true;

	/**
	 * Parent account flag: parents see all content; kids (every non-parent user) cannot
	 * read or write subjects marked as parent, nor the content filed under them. Seeded
	 * {@code true} for alice and bob.
	 */
	private Boolean parent = false;

	/**
	 * Personal UI settings as a JSON object (e.g.
	 * {@code {"defaultSubjectId":1,"layoutColumns":2}}); {@code null} until the user
	 * saves their first settings.
	 */
	private String settings;

	private String resetToken;

	private Instant resetTokenExpiry;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getUsername() {
		return username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String getNickname() {
		return nickname;
	}

	public void setNickname(String nickname) {
		this.nickname = nickname;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public Role getRole() {
		return role;
	}

	public void setRole(Role role) {
		this.role = role;
	}

	public Boolean getActive() {
		return active;
	}

	public void setActive(Boolean active) {
		this.active = active;
	}

	public Boolean getParent() {
		return parent;
	}

	public void setParent(Boolean parent) {
		this.parent = parent;
	}

	public String getSettings() {
		return settings;
	}

	public void setSettings(String settings) {
		this.settings = settings;
	}

	public String getResetToken() {
		return resetToken;
	}

	public void setResetToken(String resetToken) {
		this.resetToken = resetToken;
	}

	public Instant getResetTokenExpiry() {
		return resetTokenExpiry;
	}

	public void setResetTokenExpiry(Instant resetTokenExpiry) {
		this.resetTokenExpiry = resetTokenExpiry;
	}

}
