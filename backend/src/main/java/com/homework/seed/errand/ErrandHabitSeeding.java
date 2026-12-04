package com.homework.seed.errand;

import com.homework.service.record.HabitStateRecorder;
import com.homework.service.record.RecordEvents;
import java.util.UUID;
import org.springframework.stereotype.Component;
import com.homework.seed.SeedData.HabitSeed;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Seeds the streak state of a HABIT errand: the current/longest streak and the last
 * completion day (relative to {@code today}).
 *
 * <p>
 * Split out of the former {@code ErrandSeeder} so each errand kind's seed logic is an
 * independent, testable unit — mirroring the runtime service layer. Invoked by
 * {@link com.homework.seed.ErrandSeeder} once the errand row exists.
 */
@Component
public class ErrandHabitSeeding {

	private final HabitStateRecorder habitStateRecorder;

	public ErrandHabitSeeding(HabitStateRecorder habitStateRecorder) {
		this.habitStateRecorder = habitStateRecorder;
	}

	/**
	 * Seeds the habit's streak state row (a no-op when the seed carries none): the
	 * current/longest streak and the last completion day (relative to {@code today}).
	 */
	public void seed(UUID errandId, LocalDate today, HabitSeed habit) {
		if (habit == null) {
			return;
		}
		// The seeded streak is the record model's state — one `state` record in the
		// legacy-copy shape (occurred on the seeded last-completion day), so the record
		// read shows the seeded streak (the legacy progress shadow went with the drop).
		LocalDate last = today.plusDays(habit.lastCompletedDayOffset() == null ? 0 : habit.lastCompletedDayOffset());
		habitStateRecorder.recordHabitState(errandId, null, (double) habit.currentStreak(), habit.longestStreak(),
				RecordEvents.STATE, false, last.atStartOfDay(ZoneOffset.UTC).toInstant());
	}

}
