package com.example.testgate.registry;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL implementation of {@link DeliveryAttemptStore}.
 *
 * <p>{@link #registerAttempt(long)} uses {@code INSERT ... ON CONFLICT DO UPDATE ... RETURNING}
 * so the counter is incremented atomically, without a read-modify-write race.</p>
 */
@Repository
public class JdbcDeliveryAttemptStore implements DeliveryAttemptStore {

	static final String TABLE_NAME = "testgate_delivery_attempt";

	private static final String REGISTER_ATTEMPT = """
			INSERT INTO %1$s (result_id, attempts, status, updated_at)
			VALUES (?, 1, 'PENDING', now())
			ON CONFLICT (result_id) DO UPDATE
			   SET attempts = %1$s.attempts + 1,
			       updated_at = now()
			RETURNING attempts
			""".formatted(TABLE_NAME);

	private static final String IS_EXHAUSTED = """
			SELECT EXISTS (
			    SELECT 1 FROM %s WHERE result_id = ? AND status = 'EXHAUSTED'
			)
			""".formatted(TABLE_NAME);

	private static final String RECORD_FAILURE = """
			UPDATE %s
			   SET last_error = ?, updated_at = now()
			 WHERE result_id = ?
			""".formatted(TABLE_NAME);

	private static final String MARK_EXHAUSTED = """
			INSERT INTO %1$s (result_id, attempts, status, updated_at)
			VALUES (?, 0, 'EXHAUSTED', now())
			ON CONFLICT (result_id) DO UPDATE
			   SET status = 'EXHAUSTED', updated_at = now()
			 WHERE %1$s.status <> 'EXHAUSTED'
			""".formatted(TABLE_NAME);

	private static final String MARK_DELIVERED = "DELETE FROM %s WHERE result_id = ?".formatted(TABLE_NAME);

	private static final int MAX_ERROR_LENGTH = 2000;

	private final JdbcTemplate jdbcTemplate;

	public JdbcDeliveryAttemptStore(@Qualifier("registryJdbcTemplate") JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public boolean isExhausted(long resultId) {
		Boolean exhausted = this.jdbcTemplate.queryForObject(IS_EXHAUSTED, Boolean.class, resultId);
		return Boolean.TRUE.equals(exhausted);
	}

	@Override
	public int registerAttempt(long resultId) {
		Integer attempts = this.jdbcTemplate.queryForObject(REGISTER_ATTEMPT, Integer.class, resultId);
		return attempts == null ? 0 : attempts;
	}

	@Override
	public void recordFailure(long resultId, String error) {
		this.jdbcTemplate.update(RECORD_FAILURE, truncate(error), resultId);
	}

	@Override
	public boolean markExhausted(long resultId) {
		return this.jdbcTemplate.update(MARK_EXHAUSTED, resultId) > 0;
	}

	@Override
	public void markDelivered(long resultId) {
		this.jdbcTemplate.update(MARK_DELIVERED, resultId);
	}

	private static String truncate(String error) {
		if (error == null || error.length() <= MAX_ERROR_LENGTH) {
			return error;
		}
		return error.substring(0, MAX_ERROR_LENGTH);
	}

}
