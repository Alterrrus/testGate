package com.example.testgate.dao;

import java.sql.CallableStatement;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.example.testgate.config.TestGateProperties;

/**
 * {@link ProcedureDao} implementation based on plain JDBC callable statements.
 *
 * <p>Every statement gets a query timeout as a second line of defence: even if the
 * watchdog of the worker pool cannot interrupt the driver, MSSQL aborts the call.</p>
 */
@Repository
public class JdbcProcedureDao implements ProcedureDao {

	private static final RowMapper<ListenerResult> RESULT_ROW_MAPPER = (resultSet, rowNumber) -> new ListenerResult(
			resultSet.getLong("id"), resultSet.getString("request_id"), resultSet.getString("payload"));

	private final JdbcTemplate jdbcTemplate;

	private final TestGateProperties.ProceduresSettings settings;

	public JdbcProcedureDao(@Qualifier("jdbcTemplate") JdbcTemplate jdbcTemplate, TestGateProperties properties) {
		this.jdbcTemplate = jdbcTemplate;
		this.settings = properties.getProcedures();
	}

	@Override
	public void callProcedure1(String requestId, String payloadJson) {
		this.jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
			try (CallableStatement statement = connection
				.prepareCall("{call " + this.settings.getProcedure1() + "(?, ?)}")) {
				statement.setString(1, requestId);
				statement.setString(2, payloadJson);
				statement.setQueryTimeout(this.settings.getQueryTimeoutSeconds());
				statement.execute();
			}
			return null;
		});
	}

	@Override
	public List<ListenerResult> callProcedure2(int batchSize) {
		return this.jdbcTemplate.query("{call " + this.settings.getProcedure2() + "(?)}", statement -> {
			statement.setInt(1, batchSize);
			statement.setQueryTimeout(this.settings.getQueryTimeoutSeconds());
		}, RESULT_ROW_MAPPER);
	}

	@Override
	public void callProcedure3(long resultId) {
		this.jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
			try (CallableStatement statement = connection
				.prepareCall("{call " + this.settings.getProcedure3() + "(?)}")) {
				statement.setLong(1, resultId);
				statement.setQueryTimeout(this.settings.getQueryTimeoutSeconds());
				statement.execute();
			}
			return null;
		});
	}

}
