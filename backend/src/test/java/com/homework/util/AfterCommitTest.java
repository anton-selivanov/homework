package com.homework.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the {@link AfterCommit} timing the three content caches rely on: with an active
 * transaction the callback fires <b>only</b> when the transaction actually committed
 * (never on rollback — a rolled-back write must never reach a cache), and with no
 * transaction it fires immediately.
 */
class AfterCommitTest {

	@AfterEach
	void clearSynchronization() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void callbackFiresImmediatelyWithoutAnActiveTransaction() {
		AtomicBoolean executed = new AtomicBoolean(false);

		AfterCommit.run(() -> executed.set(true));

		assertTrue(executed.get());
	}

	@Test
	void callbackFiresWhenTheTransactionCommits() {
		TransactionSynchronizationManager.initSynchronization();
		AtomicBoolean executed = new AtomicBoolean(false);

		AfterCommit.run(() -> executed.set(true));

		assertFalse(executed.get(), "the callback must wait for the commit");
		fire(registered(), TransactionSynchronization.STATUS_COMMITTED);
		assertTrue(executed.get());
	}

	@Test
	void callbackNeverFiresWhenTheTransactionRollsBack() {
		TransactionSynchronizationManager.initSynchronization();
		AtomicBoolean executed = new AtomicBoolean(false);

		AfterCommit.run(() -> executed.set(true));

		fire(registered(), TransactionSynchronization.STATUS_ROLLED_BACK);
		assertFalse(executed.get(), "a rolled-back write must never reach a cache");
	}

	/** The synchronizations registered after the callback was armed. */
	private static List<TransactionSynchronization> registered() {
		return List.copyOf(TransactionSynchronizationManager.getSynchronizations());
	}

	private static void fire(List<TransactionSynchronization> synchronizations, int status) {
		for (TransactionSynchronization synchronization : synchronizations) {
			synchronization.afterCompletion(status);
		}
	}

}
