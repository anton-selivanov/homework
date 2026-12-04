package com.homework.seed;

/**
 * One seeder: a named, self-contained seed dataset the admin can run / drop / import /
 * export. A seeder is a single JSON file on the server ({@code <id>.json} in the packages
 * directory — see {@link SeedPackagesStore}); this record is its shape and the import /
 * export wire format.
 *
 * <p>
 * Only the {@code data} sections the seeder carries are applied when it runs (a seeder
 * seeds exactly what it defines — nothing more); the rows it creates are flagged in
 * {@code specs.seed} with this seeder's id, so it can be dropped in isolation.
 */
public record SeedPackage(String id, String name, String description, SeedData data) {

	/**
	 * How many top-level entities this seeder carries — the badge count on the admin's
	 * seeders card (users, subjects, posts, occasions, errands and quizzes; an optional
	 * book counts as one). Absent sections contribute nothing.
	 */
	public int entityCount() {
		if (data() == null) {
			return 0;
		}
		int n = size(data().users());
		n += size(data().subjects());
		n += size(data().posts());
		n += size(data().occasions());
		n += size(data().errands());
		n += size(data().quizzes());
		if (data().book() != null) {
			n++;
		}
		return n;
	}

	private static int size(java.util.List<?> list) {
		return list != null ? list.size() : 0;
	}

}
