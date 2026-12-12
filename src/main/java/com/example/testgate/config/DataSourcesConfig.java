package com.example.testgate.config;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;

/**
 * Two independent JDBC pools:
 * <ul>
 * <li>{@code dataSource} - MSSQL, used by the three stored procedures;</li>
 * <li>{@code registryDataSource} - PostgreSQL, used by the delivery attempt registry.</li>
 * </ul>
 *
 * <p>Both pools are declared explicitly so that Spring Boot does not try to auto-configure
 * a single data source and so that each pool can be configured separately.</p>
 */
@Configuration(proxyBeanMethods = false)
public class DataSourcesConfig {

	@Primary
	@Bean(name = "dataSource", destroyMethod = "close")
	public DataSource dataSource(TestGateProperties properties) {
		return pool(properties.getMssql());
	}

	@Bean(name = "registryDataSource", destroyMethod = "close")
	public DataSource registryDataSource(TestGateProperties properties) {
		return pool(properties.getRegistry());
	}

	@Primary
	@Bean(name = "jdbcTemplate")
	public JdbcTemplate jdbcTemplate(@Qualifier("dataSource") DataSource dataSource) {
		return new JdbcTemplate(dataSource);
	}

	@Bean(name = "registryJdbcTemplate")
	public JdbcTemplate registryJdbcTemplate(@Qualifier("registryDataSource") DataSource dataSource) {
		return new JdbcTemplate(dataSource);
	}

	private static HikariDataSource pool(TestGateProperties.JdbcSettings settings) {
		HikariDataSource dataSource = new HikariDataSource();
		dataSource.setJdbcUrl(settings.getUrl());
		dataSource.setUsername(settings.getUsername());
		dataSource.setPassword(settings.getPassword());
		if (StringUtils.hasText(settings.getDriverClassName())) {
			dataSource.setDriverClassName(settings.getDriverClassName());
		}
		dataSource.setPoolName(settings.getPoolName());
		dataSource.setMaximumPoolSize(settings.getMaximumPoolSize());
		dataSource.setMinimumIdle(settings.getMinimumIdle());
		dataSource.setConnectionTimeout(settings.getConnectionTimeoutMs());
		return dataSource;
	}

}
