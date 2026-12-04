package com.homework.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code app.seed.*} first-boot / seeder-packaging properties (bound as one
 * object, following the same {@code @ConfigurationProperties} pattern as
 * {@link StorageProperties}).
 *
 * <p>
 * Distinct from {@code app.seed.enabled} (the {@code @SeedComponent} gate for the boot
 * runner) — that stays as-is.
 */
@ConfigurationProperties(prefix = "app.seed")
public class SeedPackagesProperties {

	/**
	 * The server-side directory holding the <b>public</b> seeders (default
	 * {@code data/seed-packages/public}). Public seeders may be committed to git and
	 * shared; the folder is still deliberately outside the served media space
	 * ({@code uploads/**}) so only the ADMIN API reads / writes it.
	 */
	private String publicDir = "data/seed-packages/public";

	/**
	 * The server-side directory holding the <b>private</b> seeders (default
	 * {@code data/seed-packages/private}). Private seeders (e.g. the family seeder with
	 * real accounts + password hashes) are kept out of git; new / imported seeders
	 * default here.
	 */
	private String privateDir = "data/seed-packages/private";

	/** The first-boot admin login (default {@code admin}). */
	private String adminUsername = "admin";

	/**
	 * The first-boot admin password (default blank → a random one is generated and
	 * written to the log on first launch, the usual first-boot convention). Only applied
	 * when the admin is <i>created</i>; an existing admin is never touched.
	 */
	private String adminPassword = "";

	public String getPublicDir() {
		return publicDir;
	}

	public void setPublicDir(String publicDir) {
		this.publicDir = publicDir;
	}

	public String getPrivateDir() {
		return privateDir;
	}

	public void setPrivateDir(String privateDir) {
		this.privateDir = privateDir;
	}

	public String getAdminUsername() {
		return adminUsername;
	}

	public void setAdminUsername(String adminUsername) {
		this.adminUsername = adminUsername;
	}

	public String getAdminPassword() {
		return adminPassword;
	}

	public void setAdminPassword(String adminPassword) {
		this.adminPassword = adminPassword;
	}

}
