package com.homework.dto.seed;

import com.homework.seed.SeedPackage;

/**
 * A list-row view of a seeder (the admin's seeders card): its identity + what it seeds +
 * how much of it is seeded right now + how many entities it carries + whether it is the
 * current active-editable target.
 */
public record SeedPackageSummary(String id, String name, String description, long seededRows, long seededUsers,
		int entityCount, boolean active, String scope) {

	public SeedPackageSummary(SeedPackage seedPackage, long seededRows, long seededUsers, int entityCount,
			boolean active, String scope) {
		this(seedPackage.id(), seedPackage.name(), seedPackage.description(), seededRows, seededUsers, entityCount,
				active, scope);
	}

}
