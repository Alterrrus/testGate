package com.example.testgate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ProcedureDao;
import com.example.testgate.support.LogCapture;

class Procedure1ServiceTest {

	private final ProcedureDao procedures = mock(ProcedureDao.class);

	private final ExecutorService executor = Executors.newFixedThreadPool(2);

	private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor();

	private final CountDownLatch release = new CountDownLatch(1);

	private LogCapture logs;

	@AfterEach
	void tearDown() {
		this.release.countDown();
		this.executor.shutdownNow();
		this.watchdog.shutdownNow();
		if (this.logs != null) {
			this.logs.detach();
		}
	}

	@Test
	void runsProcedure1OnAWorkerThread() {
		Procedure1Service service = service(2000);

		service.submit("request-1", "{\"value\":1}").join();

		verify(this.procedures).callProcedure1("request-1", "{\"value\":1}");
	}

	@Test
	void interruptsTheWorkerAndLogsAnErrorWhenTheTimeoutIsExceeded() throws Exception {
		AtomicBoolean interrupted = new AtomicBoolean();
		CountDownLatch started = new CountDownLatch(1);
		doAnswer(invocation -> {
			started.countDown();
			try {
				this.release.await(10, TimeUnit.SECONDS);
			}
			catch (InterruptedException ex) {
				interrupted.set(true);
				this.release.await(10, TimeUnit.SECONDS);
			}
			return null;
		}).when(this.procedures).callProcedure1(any(), any());

		this.logs = LogCapture.attach(Procedure1Service.class);
		Procedure1Service service = service(150);

		CompletableFuture<Void> completion = service.submit("request-timeout", "{}");

		assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
		assertThatThrownBy(completion::join).isInstanceOf(CompletionException.class)
			.hasCauseInstanceOf(ProcedureTimeoutException.class);
		awaitTrue(interrupted::get, Duration.ofSeconds(3));
		awaitTrue(() -> this.logs.hasErrorContaining("exceeded the 150 ms timeout"), Duration.ofSeconds(3));
	}

	private Procedure1Service service(long timeoutMs) {
		TestGateProperties properties = new TestGateProperties();
		properties.getProcedure1().setTimeoutMs(timeoutMs);
		return new Procedure1Service(this.procedures, this.executor, this.watchdog, properties);
	}

	private static void awaitTrue(BooleanSupplier condition, Duration timeout) throws InterruptedException {
		long deadline = System.nanoTime() + timeout.toNanos();
		while (System.nanoTime() < deadline) {
			if (condition.getAsBoolean()) {
				return;
			}
			Thread.sleep(20);
		}
		assertThat(condition.getAsBoolean()).as("condition was not met within %s", timeout).isTrue();
	}

}
