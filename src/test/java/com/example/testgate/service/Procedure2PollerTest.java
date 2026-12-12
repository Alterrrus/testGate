package com.example.testgate.service;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;

import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;
import com.example.testgate.dao.ProcedureDao;

class Procedure2PollerTest {

	private final ProcedureDao procedures = mock(ProcedureDao.class);

	private final ResultDeliveryService deliveryService = mock(ResultDeliveryService.class);

	private final Executor directExecutor = Runnable::run;

	@Test
	void processesEveryPolledResultOnTheListenerPool() {
		ListenerResult first = new ListenerResult(1L, "request-1", "{}");
		ListenerResult second = new ListenerResult(2L, "request-2", "{}");
		when(this.procedures.callProcedure2(10)).thenReturn(List.of(first, second));

		poller().poll();

		verify(this.procedures).callProcedure2(10);
		verify(this.deliveryService).deliver(first);
		verify(this.deliveryService).deliver(second);
	}

	@Test
	void keepsProcessingOtherResultsWhenOneDeliveryFails() {
		ListenerResult failing = new ListenerResult(1L, "request-1", "{}");
		ListenerResult healthy = new ListenerResult(2L, "request-2", "{}");
		when(this.procedures.callProcedure2(10)).thenReturn(List.of(failing, healthy));
		doThrow(new IllegalStateException("delivery exploded")).when(this.deliveryService).deliver(failing);
		Procedure2Poller poller = poller();

		assertThatNoException().isThrownBy(poller::poll);

		verify(this.deliveryService).deliver(healthy);
	}

	@Test
	void survivesAFailingPoll() {
		when(this.procedures.callProcedure2(anyInt())).thenThrow(new IllegalStateException("database is down"));
		Procedure2Poller poller = poller();

		assertThatNoException().isThrownBy(poller::poll);
	}

	private Procedure2Poller poller() {
		TestGateProperties properties = new TestGateProperties();
		properties.getListener().setBatchSize(10);
		return new Procedure2Poller(this.procedures, this.deliveryService, this.directExecutor, properties);
	}

}
