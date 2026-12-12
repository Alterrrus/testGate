package com.example.testgate.registry;

/**
 * Persistent registry of delivery attempts.
 *
 * <p>It lives in PostgreSQL so that attempt counters survive an application restart and a
 * result which already used all of its attempts is not retried (and not reported by e-mail)
 * again after a restart.</p>
 */
public interface DeliveryAttemptStore {

	/** {@code true} when the result has exhausted all of its delivery attempts. */
	boolean isExhausted(long resultId);

	/**
	 * Atomically increments and returns the number of attempts made for the result.
	 * The very first call returns {@code 1}.
	 */
	int registerAttempt(long resultId);

	/** Stores the error of the last failed attempt (for diagnostics). */
	void recordFailure(long resultId, String error);

	/**
	 * Marks the result as undeliverable.
	 * @return {@code true} only for the first call, so the notification is sent exactly once
	 * even across restarts
	 */
	boolean markExhausted(long resultId);

	/** Forgets the result after a successful delivery. */
	void markDelivered(long resultId);

}
