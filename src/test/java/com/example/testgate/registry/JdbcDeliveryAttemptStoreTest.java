package com.example.testgate.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.testgate.client.ResultSenderClient;
import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;
import com.example.testgate.dao.ProcedureDao;
import com.example.testgate.notify.FailureMailNotifier;
import com.example.testgate.service.ResultDeliveryService;

/**
 * Integration test of the PostgreSQL registry. It runs only when a database is provided, e.g.
 *
 * <pre>
 * TESTGATE_TEST_PG_URL=jdbc:postgresql://localhost:5432/testgate \
 * TESTGATE_TEST_PG_USER=testgate TESTGATE_TEST_PG_PASSWORD=testgate ./gradlew test
 * </pre>
 */
@EnabledIfEnvironmentVariable(named = "TESTGATE_TEST_PG_URL", matches = ".+")
class JdbcDeliveryAttemptStoreTest {

	private static HikariDataSource dataSource;

	private static JdbcTemplate jdbcTemplate;

	private static JdbcDeliveryAttemptStore store;

	@BeforeAll
	static void createStore() throws Exception {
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
		store = new JdbcDeliveryAttemptStore(jdbcTemplate);
	}

	@AfterAll
	static void closeStore() {
		if (dataSource != null) {
			dataSource.close();
		}
	}

	@BeforeEach
	void cleanUp() {
		jdbcTemplate.update("DELETE FROM " + JdbcDeliveryAttemptStore.TABLE_NAME);
	}

	@Test
	void keepsTheAttemptCounterAcrossStoreInstances() {
		assertThat(store.registerAttempt(42L)).isEqualTo(1);
		assertThat(store.registerAttempt(42L)).isEqualTo(2);

		JdbcDeliveryAttemptStore afterRestart = new JdbcDeliveryAttemptStore(jdbcTemplate);

		assertThat(afterRestart.registerAttempt(42L)).isEqualTo(3);
	}

	@Test
	void appliesTheLiquibaseChangelog() {
		Integer appliedChangesets = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM databasechangelog WHERE id = '001-create-testgate-delivery-attempt'",
				Integer.class);

		assertThat(appliedChangesets).isEqualTo(1);
	}

	@Test
	void reportsExhaustionOnlyOnce() {
		assertThat(store.markExhausted(42L)).isTrue();
		assertThat(store.markExhausted(42L)).isFalse();
		assertThat(store.isExhausted(42L)).isTrue();
		assertThat(store.isExhausted(43L)).isFalse();
	}

	@Test
	void storesTheLastError() {
		store.registerAttempt(42L);
		store.recordFailure(42L, "receiver is down");

		String lastError = jdbcTemplate.queryForObject(
				"SELECT last_error FROM " + JdbcDeliveryAttemptStore.TABLE_NAME + " WHERE result_id = 42",
				String.class);

		assertThat(lastError).isEqualTo("receiver is down");
	}

	@Test
	void forgetsDeliveredResults() {
		store.registerAttempt(42L);
		store.markDelivered(42L);

		assertThat(store.isExhausted(42L)).isFalse();
		assertThat(store.registerAttempt(42L)).isEqualTo(1);
	}

	@Test
	void aRestartedApplicationDoesNotRetryOrNotifyTheSameResultAgain() {
		ResultSenderClient sender = mock(ResultSenderClient.class);
		ProcedureDao procedures = mock(ProcedureDao.class);
		FailureMailNotifier mail = mock(FailureMailNotifier.class);
		doThrow(new IllegalStateException("receiver is down")).when(sender).send(any());
		ListenerResult result = new ListenerResult(77L, "request-77", "{}");

		// first run of the application: both attempts fail, the mail goes out once
		new ResultDeliveryService(sender, procedures, store, mail, deliveryProperties(2)).deliver(result);
		verify(sender, times(2)).send(any());
		verify(mail).notifyDeliveryFailure(eq(result), eq(2), any());

		// the application is restarted: the state comes from PostgreSQL
		ResultSenderClient senderAfterRestart = mock(ResultSenderClient.class);
		ProcedureDao proceduresAfterRestart = mock(ProcedureDao.class);
		FailureMailNotifier mailAfterRestart = mock(FailureMailNotifier.class);
		new ResultDeliveryService(senderAfterRestart, proceduresAfterRestart, store, mailAfterRestart,
				deliveryProperties(2))
			.deliver(result);

		verifyNoInteractions(senderAfterRestart, mailAfterRestart);
		verify(proceduresAfterRestart, never()).callProcedure3(anyLong());
	}

	private static TestGateProperties deliveryProperties(int maxAttempts) {
		TestGateProperties properties = new TestGateProperties();
		properties.getDelivery().setMaxAttempts(maxAttempts);
		properties.getDelivery().setBackoffMs(1);
		properties.getDelivery().setBackoffMultiplier(1.0);
		return properties;
	}

}
