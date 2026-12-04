package com.homework.util;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Runs a callback once the surrounding transaction commits (or immediately when there is
 * no active transaction).
 *
 * <p>
 * Shared by the in-memory content caches ({@code ReferenceIndex} / {@code ReportIndex})
 * so a cache delta is never computed from an uncommitted transaction's partial state.
 * Living in {@code util} (next to the other framework-adjacent helpers) keeps the two
 * cache packages from depending on each other just to reuse this.
 */
public final class AfterCommit {

	private AfterCommit() {
	}

	public static void run(Runnable action) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status == TransactionSynchronization.STATUS_COMMITTED) {
						action.run();
					}
				}
			});
		}
		else {
			action.run();
		}
	}

}
