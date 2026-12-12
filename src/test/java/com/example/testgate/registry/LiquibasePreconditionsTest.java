package com.example.testgate.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Verifies that the Liquibase changelog tolerates tables which already exist in the database,
 * for example because they were created manually or by a previous version of the application.
 *
 * <p>The test works in its own schema, so it does not interfere with the other integration
 * tests that use the default {@code public} schema.</p>
 */
@EnabledIfEnvironmentVariable(named = "TESTGATE_TEST_PG_URL", matches = ".+")
class LiquibasePreconditionsTest {

	private static final String SCHEMA = "testgate_preconditions_check";

	private static HikariDataSource dataSource;

	private static JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void prepareDatabase() throws Exception {
		String url = System.getenv("TESTGATE_TEST_PG_URL");
		String username = System.getenv().getOrDefault("TESTGATE_TEST_PG_USER", "testgate");
		String password = System.getenv().getOrDefault("TESTGATE_TEST_PG_PASSWORD", "");

		try (Connection connection = DriverManager.getConnection(url, username, password);
				Statement statement = connection.createStatement()) {
			statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
			statement.execute("CREATE SCHEMA " + SCHEMA);
		}

		HikariConfig config = new HikariConfig();
		config.setJdbcUrl(url);
		config.setUsername(username);
		config.setPassword(password);
		config.setSchema(SCHEMA);
		dataSource = new HikariDataSource(config);
		jdbcTemplate = new JdbcTemplate(dataSource);

		// tables created before Liquibase existed / before the schangelog was applied
		jdbcTemplate.execute("""
				CREATE TABLE testgate_delivery_attempt (
				    result_id  BIGINT PRIMARY KEY,
				    attempts   INTEGER NOT NULL DEFAULT 0,
				    status     VARCHAR(16) NOT NULL DEFAULT 'PENDING',
				    last_error TEXT,
				    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
				)
				""");
		jdbcTemplate.execute("""
				CREATE TABLE testgate_result (
				    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
				    request_id TEXT NOT NULL,
				    payload    TEXT NOT NULL,
				    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
				    read_at    TIMESTAMP WITH TIME ZONE
				)
				""");

		runLiquibase();
	}

	@AfterAll
	static void dropSchema() throws Exception {
		if (dataSource != null) {
			dataSource.close();
		}
		try (Connection connection = DriverManager.getConnection(System.getenv("TESTGATE_TEST_PG_URL"),
				System.getenv().getOrDefault("TESTGATE_TEST_PG_USER", "testgate"),
				System.getenv().getOrDefault("TESTGATE_TEST_PG_PASSWORD", ""));
				Statement statement = connection.createStatement()) {
			statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
		}
	}

	@Test
	void marksPreExistingTablesAsAlreadyRan() {
		assertThat(execType("001-create-testgate-delivery-attempt")).isEqualTo("MARK_RAN");
		assertThat(execType("002-create-testgate-result-table")).isEqualTo("MARK_RAN");
	}

	@Test
	void addsTheMissingCheckConstraintAndIndex() {
		assertThat(count("""
				SELECT count(*) FROM pg_constraint
				WHERE conname = 'ck_testgate_delivery_attempt_status'
				  AND conrelid = 'testgate_delivery_attempt'::regclass
				""")).isEqualTo(1);
		assertThat(count("""
				SELECT count(*) FROM pg_indexes
				WHERE schemaname = ? AND indexname = 'ix_testgate_result_unread'
				""", SCHEMA)).isEqualTo(1);
	}

	@Test
	void createsTheProceduresInTheSameSchema() {
		assertThat(count("""
				SELECT count(*) FROM pg_proc p
				JOIN pg_namespace n ON n.oid = p.pronamespace
				WHERE n.nspname = ?
				  AND p.proname IN ('procedure1', 'procedure2', 'procedure3')
				""", SCHEMA)).isEqualTo(3);
	}

	@Test
	void doesNothingOnTheSecondRun() {
		assertThatCode(LiquibasePreconditionsTest::runLiquibase).doesNotThrowAnyException();
		assertThat(count("SELECT count(*) FROM databasechangelog")).isEqualTo(7);
	}

	private static void runLiquibase() throws Exception {
		SpringLiquibase liquibase = new SpringLiquibase();
		liquibase.setDataSource(dataSource);
		liquibase.setDefaultSchema(SCHEMA);
		liquibase.setLiquibaseSchema(SCHEMA);
		liquibase.setChangeLog("classpath:db/changelog/db.changelog-master.yaml");
		liquibase.afterPropertiesSet();
	}

	private static String execType(String changesetId) {
		return jdbcTemplate.queryForObject("SELECT exectype FROM databasechangelog WHERE id = ?", String.class,
				changesetId);
	}

	private static int count(String sql, Object... args) {
		Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
		return value == null ? 0 : value;
	}

}
