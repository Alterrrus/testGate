package com.example.testgate.registry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Creates the delivery attempt table in PostgreSQL on startup (idempotent).
 *
 * <p>Fail-fast is intentional: without the registry the service cannot guarantee that a
 * result is not retried after a restart, so it refuses to start instead of silently
 * degrading.</p>
 */
@Component
@ConditionalOnProperty(prefix = "testgate.registry", name = "initialize-schema", havingValue = "true",
		matchIfMissing = true)
public class RegistrySchemaInitializer implements InitializingBean {

	private static final Logger log = LoggerFactory.getLogger(RegistrySchemaInitializer.class);

	static final String DDL = """
			CREATE TABLE IF NOT EXISTS %s (
			    result_id  BIGINT PRIMARY KEY,
			    attempts   INTEGER NOT NULL DEFAULT 0,
			    status     VARCHAR(16) NOT NULL DEFAULT 'PENDING',
			    last_error TEXT,
			    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
			    CONSTRAINT ck_testgate_delivery_attempt_status CHECK (status IN ('PENDING', 'EXHAUSTED'))
			)
			""".formatted(JdbcDeliveryAttemptStore.TABLE_NAME);

	private final JdbcTemplate jdbcTemplate;

	public RegistrySchemaInitializer(@Qualifier("registryJdbcTemplate") JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public void afterPropertiesSet() {
		try {
			this.jdbcTemplate.execute(DDL);
			log.info("delivery attempt registry table '{}' is ready", JdbcDeliveryAttemptStore.TABLE_NAME);
		}
		catch (DataAccessException failure) {
			throw new IllegalStateException(
					"cannot initialize the delivery attempt registry in PostgreSQL, check testgate.registry.*",
					failure);
		}
	}

}
