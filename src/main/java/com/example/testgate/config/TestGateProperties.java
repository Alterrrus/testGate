package com.example.testgate.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * All tunables of the service, bound from the {@code testgate.*} configuration namespace.
 */
@ConfigurationProperties(prefix = "testgate")
public class TestGateProperties {

	private final ProceduresSettings procedures = new ProceduresSettings();

	private final JdbcSettings mssql = new JdbcSettings();

	private final JdbcSettings registry = new JdbcSettings();

	private final Procedure1Settings procedure1 = new Procedure1Settings();

	private final ListenerSettings listener = new ListenerSettings();

	private final DeliverySettings delivery = new DeliverySettings();

	private final ResultSenderSettings resultSender = new ResultSenderSettings();

	private final MailSettings mail = new MailSettings();

	public ProceduresSettings getProcedures() {
		return this.procedures;
	}

	public JdbcSettings getMssql() {
		return this.mssql;
	}

	public JdbcSettings getRegistry() {
		return this.registry;
	}

	public Procedure1Settings getProcedure1() {
		return this.procedure1;
	}

	public ListenerSettings getListener() {
		return this.listener;
	}

	public DeliverySettings getDelivery() {
		return this.delivery;
	}

	public ResultSenderSettings getResultSender() {
		return this.resultSender;
	}

	public MailSettings getMail() {
		return this.mail;
	}

	public static class ProceduresSettings {

		/** Stored procedure that processes an incoming request. */
		private String procedure1 = "dbo.procedure1";

		/** Stored procedure that returns accumulated results of procedure1. */
		private String procedure2 = "dbo.procedure2";

		/** Stored procedure that confirms that a result has been consumed. */
		private String procedure3 = "dbo.procedure3";

		/** JDBC statement timeout applied to every stored procedure call. */
		private int queryTimeoutSeconds = 10;

		public String getProcedure1() {
			return this.procedure1;
		}

		public void setProcedure1(String procedure1) {
			this.procedure1 = procedure1;
		}

		public String getProcedure2() {
			return this.procedure2;
		}

		public void setProcedure2(String procedure2) {
			this.procedure2 = procedure2;
		}

		public String getProcedure3() {
			return this.procedure3;
		}

		public void setProcedure3(String procedure3) {
			this.procedure3 = procedure3;
		}

		public int getQueryTimeoutSeconds() {
			return this.queryTimeoutSeconds;
		}

		public void setQueryTimeoutSeconds(int queryTimeoutSeconds) {
			this.queryTimeoutSeconds = queryTimeoutSeconds;
		}

	}

	public static class Procedure1Settings {

		/** Number of worker threads calling procedure1 concurrently. */
		private int threadCount = 8;

		/** Capacity of the queue in front of the workers; overflow is rejected with HTTP 503. */
		private int queueCapacity = 256;

		/** Per-thread execution timeout in milliseconds. */
		private long timeoutMs = 5000;

		public int getThreadCount() {
			return this.threadCount;
		}

		public void setThreadCount(int threadCount) {
			this.threadCount = threadCount;
		}

		public int getQueueCapacity() {
			return this.queueCapacity;
		}

		public void setQueueCapacity(int queueCapacity) {
			this.queueCapacity = queueCapacity;
		}

		public long getTimeoutMs() {
			return this.timeoutMs;
		}

		public void setTimeoutMs(long timeoutMs) {
			this.timeoutMs = timeoutMs;
		}

	}

	/**
	 * Connection settings of one JDBC pool. Used twice: for the MSSQL procedures
	 * ({@code testgate.mssql.*}) and for the PostgreSQL delivery attempt registry
	 * ({@code testgate.registry.*}).
	 */
	public static class JdbcSettings {

		private String url;

		private String username;

		private String password;

		private String driverClassName;

		private String poolName = "testgate-db";

		private int maximumPoolSize = 10;

		private int minimumIdle = 1;

		private long connectionTimeoutMs = 5000;

		private boolean initializeSchema = false;

		public String getUrl() {
			return this.url;
		}

		public void setUrl(String url) {
			this.url = url;
		}

		public String getUsername() {
			return this.username;
		}

		public void setUsername(String username) {
			this.username = username;
		}

		public String getPassword() {
			return this.password;
		}

		public void setPassword(String password) {
			this.password = password;
		}

		public String getDriverClassName() {
			return this.driverClassName;
		}

		public void setDriverClassName(String driverClassName) {
			this.driverClassName = driverClassName;
		}

		public String getPoolName() {
			return this.poolName;
		}

		public void setPoolName(String poolName) {
			this.poolName = poolName;
		}

		public int getMaximumPoolSize() {
			return this.maximumPoolSize;
		}

		public void setMaximumPoolSize(int maximumPoolSize) {
			this.maximumPoolSize = maximumPoolSize;
		}

		public int getMinimumIdle() {
			return this.minimumIdle;
		}

		public void setMinimumIdle(int minimumIdle) {
			this.minimumIdle = minimumIdle;
		}

		public long getConnectionTimeoutMs() {
			return this.connectionTimeoutMs;
		}

		public void setConnectionTimeoutMs(long connectionTimeoutMs) {
			this.connectionTimeoutMs = connectionTimeoutMs;
		}

		public boolean isInitializeSchema() {
			return this.initializeSchema;
		}

		public void setInitializeSchema(boolean initializeSchema) {
			this.initializeSchema = initializeSchema;
		}

	}

	public static class ListenerSettings {

		/** Master switch for the procedure2 polling scheduler. */
		private boolean enabled = true;

		/** Maximum number of results requested from procedure2 per poll. */
		private int batchSize = 100;

		/** Number of threads processing polled results concurrently. */
		private int threadCount = 4;

		/** Capacity of the queue in front of the listener workers. */
		private int queueCapacity = 1000;

		/** Delay between the end of one poll and the start of the next one. */
		private long pollIntervalMs = 5000;

		/** Delay before the very first poll after startup. */
		private long initialDelayMs = 10000;

		public boolean isEnabled() {
			return this.enabled;
		}

		public void setEnabled(boolean enabled) {
			this.enabled = enabled;
		}

		public int getBatchSize() {
			return this.batchSize;
		}

		public void setBatchSize(int batchSize) {
			this.batchSize = batchSize;
		}

		public int getThreadCount() {
			return this.threadCount;
		}

		public void setThreadCount(int threadCount) {
			this.threadCount = threadCount;
		}

		public int getQueueCapacity() {
			return this.queueCapacity;
		}

		public void setQueueCapacity(int queueCapacity) {
			this.queueCapacity = queueCapacity;
		}

		public long getPollIntervalMs() {
			return this.pollIntervalMs;
		}

		public void setPollIntervalMs(long pollIntervalMs) {
			this.pollIntervalMs = pollIntervalMs;
		}

		public long getInitialDelayMs() {
			return this.initialDelayMs;
		}

		public void setInitialDelayMs(long initialDelayMs) {
			this.initialDelayMs = initialDelayMs;
		}

	}

	public static class DeliverySettings {

		/** Total number of delivery attempts (initial attempt included). */
		private int maxAttempts = 5;

		/** Delay before the second delivery attempt. */
		private long backoffMs = 2000;

		/** Multiplier applied to the backoff after every failed attempt. */
		private double backoffMultiplier = 2.0;

		/** Upper bound for the backoff delay. */
		private long maxBackoffMs = 30000;

		public int getMaxAttempts() {
			return this.maxAttempts;
		}

		public void setMaxAttempts(int maxAttempts) {
			this.maxAttempts = maxAttempts;
		}

		public long getBackoffMs() {
			return this.backoffMs;
		}

		public void setBackoffMs(long backoffMs) {
			this.backoffMs = backoffMs;
		}

		public double getBackoffMultiplier() {
			return this.backoffMultiplier;
		}

		public void setBackoffMultiplier(double backoffMultiplier) {
			this.backoffMultiplier = backoffMultiplier;
		}

		public long getMaxBackoffMs() {
			return this.maxBackoffMs;
		}

		public void setMaxBackoffMs(long maxBackoffMs) {
			this.maxBackoffMs = maxBackoffMs;
		}

	}

	public static class ResultSenderSettings {

		/** Base URL of the remote receiver that consumes procedure2 results. */
		private String url = "http://localhost:8090";

		public String getUrl() {
			return this.url;
		}

		public void setUrl(String url) {
			this.url = url;
		}

	}

	public static class MailSettings {

		/** Enables e-mail notifications about undeliverable results. */
		private boolean enabled = true;

		private String from = "testgate@example.com";

		/** Comma separated list of recipients. */
		private String to = "ops@example.com";

		public boolean isEnabled() {
			return this.enabled;
		}

		public void setEnabled(boolean enabled) {
			this.enabled = enabled;
		}

		public String getFrom() {
			return this.from;
		}

		public void setFrom(String from) {
			this.from = from;
		}

		public String getTo() {
			return this.to;
		}

		public void setTo(String to) {
			this.to = to;
		}

	}

}
