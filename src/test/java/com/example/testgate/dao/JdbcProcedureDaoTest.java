package com.example.testgate.dao;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.testgate.config.TestGateProperties;

/**
 * Integration test of the procedure calls against a real PostgreSQL database. The schema and
 * the procedures are created by the Liquibase changelog, exactly as in production.
 */
@EnabledIfEnvironmentVariable(named = "TESTGATE_TEST_PG_URL", matches = ".+")
class JdbcProcedureDaoTest {

	private static HikariDataSource dataSource;

	private static JdbcTemplate jdbcTemplate;

	private static JdbcProcedureDao dao;

	@BeforeAll
	static void createDao() throws Exception {
		HikariConfig config = new HikariConfig();
		config.setJdbcUrl(System.getenv("TESTGATE_TEST_PG_URL"));
		config.setUsername(System.getenv().getOrDefault("TESTGATE_TEST_PG_USER", "testgate"));
		config.setPassword(System.getenv().getOrDefault("TESTGATE_TEST_PG_PASSWORD", ""));
		config.setMaximumPoolSize(2);
		dataSource = new HikariDataSource(config);

		SpringLiquibase liquibase = new SpringLiquibase();
		liquibase.setDataSource(dataSource);
		liquibase.setChangeLog("classpath:db/changelog/db.changelog-master.yaml");
		liquibase.afterPropertiesSet();

		jdbcTemplate = new JdbcTemplate(dataSource);
		dao = new JdbcProcedureDao(jdbcTemplate, new TestGateProperties());
	}

	@AfterAll
	static void closeDao() {
		if (dataSource != null) {
			dataSource.close();
		}
	}

	@BeforeEach
	void cleanResults() {
		jdbcTemplate.update("DELETE FROM testgate_result");
	}

	@Test
	void procedure1StoresTheResultAndProcedure2ReturnsIt() {
		dao.callProcedure1("request-1", "{\"amount\":42}");

		List<ListenerResult> results = dao.callProcedure2(10);

		assertThat(results).hasSize(1);
		ListenerResult result = results.getFirst();
		assertThat(result.id()).isPositive();
		assertThat(result.requestId()).isEqualTo("request-1");
		assertThat(result.payload()).isEqualTo("{\"amount\":42}");
	}

	@Test
	void procedure3MarksTheResultAsConsumed() {
		dao.callProcedure1("request-1", "{}");
		long resultId = dao.callProcedure2(10).getFirst().id();

		dao.callProcedure3(resultId);

		assertThat(dao.callProcedure2(10)).isEmpty();
	}

	@Test
	void procedure2RespectsTheBatchSize() {
		dao.callProcedure1("request-1", "{}");
		dao.callProcedure1("request-2", "{}");
		dao.callProcedure1("request-3", "{}");

		assertThat(dao.callProcedure2(2)).hasSize(2);
	}

}
