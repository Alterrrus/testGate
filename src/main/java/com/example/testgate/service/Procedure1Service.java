package com.example.testgate.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ProcedureDao;

/**
 * Runs procedure1 on a bounded worker pool.
 *
 * <p>Every submitted request is guarded by its own watchdog task: when the configured
 * timeout elapses, the worker thread is interrupted (cancelled) and an error is logged.</p>
 */
@Service
public class Procedure1Service {

	private static final Logger log = LoggerFactory.getLogger(Procedure1Service.class);

	private final ProcedureDao procedures;

	private final ExecutorService executor;

	private final ScheduledExecutorService watchdog;

	private final long timeoutMs;

	public Procedure1Service(ProcedureDao procedures, @Qualifier("procedure1Executor") ExecutorService executor,
			@Qualifier("timeoutWatchdog") ScheduledExecutorService watchdog, TestGateProperties properties) {
		this.procedures = procedures;
		this.executor = executor;
		this.watchdog = watchdog;
		this.timeoutMs = properties.getProcedure1().getTimeoutMs();
	}

	/**
	 * Schedules procedure1 for the given request and returns a stage that completes when the
	 * procedure has finished, failed or timed out.
	 * @throws java.util.concurrent.RejectedExecutionException if the worker queue is full
	 */
	public CompletableFuture<Void> submit(String requestId, String payloadJson) {
		CompletableFuture<Void> completion = new CompletableFuture<>();
		Future<?> task = this.executor.submit(() -> {
			try {
				this.procedures.callProcedure1(requestId, payloadJson);
				completion.complete(null);
				log.debug("procedure1 finished for request {}", requestId);
			}
			catch (Throwable failure) {
				completion.completeExceptionally(failure);
			}
		});

		ScheduledFuture<?> guard = this.watchdog.schedule(() -> {
			if (completion.isDone()) {
				return;
			}
			boolean cancelled = task.cancel(true);
			log.error("procedure1 exceeded the {} ms timeout for request {} (worker interrupted: {})", this.timeoutMs,
					requestId, cancelled);
			completion.completeExceptionally(new ProcedureTimeoutException(requestId, this.timeoutMs));
		}, this.timeoutMs, TimeUnit.MILLISECONDS);

		completion.whenComplete((ignored, failure) -> {
			guard.cancel(false);
			if (failure != null && !(failure instanceof ProcedureTimeoutException)) {
				log.error("procedure1 failed for request {}", requestId, failure);
			}
		});
		return completion;
	}

}
