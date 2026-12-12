package com.example.testgate.config;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Thread pools used for the procedure1 workers, the procedure2 listener workers and the
 * per-request timeout watchdog.
 */
@Configuration(proxyBeanMethods = false)
public class ExecutorsConfig {

	@Bean(name = "procedure1Executor", destroyMethod = "shutdown")
	public ExecutorService procedure1Executor(TestGateProperties properties) {
		TestGateProperties.Procedure1Settings settings = properties.getProcedure1();
		ThreadPoolExecutor executor = new ThreadPoolExecutor(settings.getThreadCount(), settings.getThreadCount(),
				0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(settings.getQueueCapacity()),
				threadFactory("procedure1-"), new ThreadPoolExecutor.AbortPolicy());
		executor.prestartAllCoreThreads();
		return executor;
	}

	@Bean(name = "listenerExecutor", destroyMethod = "shutdown")
	public ExecutorService listenerExecutor(TestGateProperties properties) {
		TestGateProperties.ListenerSettings settings = properties.getListener();
		return new ThreadPoolExecutor(settings.getThreadCount(), settings.getThreadCount(), 0L, TimeUnit.MILLISECONDS,
				new LinkedBlockingQueue<>(settings.getQueueCapacity()), threadFactory("listener-"),
				new ThreadPoolExecutor.CallerRunsPolicy());
	}

	@Bean(name = "timeoutWatchdog", destroyMethod = "shutdown")
	public ScheduledExecutorService timeoutWatchdog() {
		return Executors.newSingleThreadScheduledExecutor(threadFactory("procedure1-watchdog-"));
	}

	private static ThreadFactory threadFactory(String prefix) {
		AtomicInteger counter = new AtomicInteger();
		return runnable -> {
			Thread thread = new Thread(runnable, prefix + counter.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		};
	}

}
