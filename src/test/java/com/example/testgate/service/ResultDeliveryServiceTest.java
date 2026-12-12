package com.example.testgate.service;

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

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import com.example.testgate.client.OutboundResult;
import com.example.testgate.client.ResultSenderClient;
import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;
import com.example.testgate.dao.ProcedureDao;
import com.example.testgate.notify.FailureMailNotifier;
import com.example.testgate.registry.DeliveryAttemptStore;

class ResultDeliveryServiceTest {

	private final ResultSenderClient sender = mock(ResultSenderClient.class);

	private final ProcedureDao procedures = mock(ProcedureDao.class);

	private final FailureMailNotifier mailNotifier = mock(FailureMailNotifier.class);

	private final InMemoryDeliveryAttemptStore store = new InMemoryDeliveryAttemptStore();

	private final ListenerResult result = new ListenerResult(7L, "request-7", "{\"status\":\"OK\"}");

	@Test
	void sendsTheResultAndConfirmsItWithProcedure3() {
		service(5).deliver(this.result);

		verify(this.sender).send(new OutboundResult(7L, "request-7", "{\"status\":\"OK\"}"));
		verify(this.procedures).callProcedure3(7L);
		verifyNoInteractions(this.mailNotifier);
		assertThat(this.store.attempts(7L)).isZero();
	}

	@Test
	void retriesFiveTimesThenSendsOneMail() {
		doThrow(new IllegalStateException("receiver is down")).when(this.sender).send(any());

		service(5).deliver(this.result);

		verify(this.sender, times(5)).send(any());
		verify(this.procedures, never()).callProcedure3(anyLong());
		verify(this.mailNotifier).notifyDeliveryFailure(eq(this.result), eq(5), any(Throwable.class));
		assertThat(this.store.attempts(7L)).isEqualTo(5);
		assertThat(this.store.isExhausted(7L)).isTrue();
	}

	@Test
	void acknowledgesAfterATransientFailure() {
		doThrow(new IllegalStateException("timeout")).doAnswer(invocation -> null)
			.when(this.sender)
			.send(any());

		service(5).deliver(this.result);

		verify(this.sender, times(2)).send(any());
		verify(this.procedures).callProcedure3(7L);
		verifyNoInteractions(this.mailNotifier);
	}

	@Test
	void continuesFromThePersistedAttemptCountAfterARestart() {
		// the previous instance managed to persist four failed attempts
		this.store.seed(7L, 4, false);

		service(5).deliver(this.result);

		verify(this.sender, times(1)).send(any());
		verify(this.procedures).callProcedure3(7L);
		verifyNoInteractions(this.mailNotifier);
		assertThat(this.store.attempts(7L)).isZero();
	}

	@Test
	void doesNotSendAnotherMailWhenTheResultIsAlreadyExhausted() {
		doThrow(new IllegalStateException("receiver is down")).when(this.sender).send(any());
		ResultDeliveryService service = service(2);

		service.deliver(this.result);
		service.deliver(this.result);

		verify(this.sender, times(2)).send(any());
		verify(this.mailNotifier, times(1)).notifyDeliveryFailure(eq(this.result), eq(2), any(Throwable.class));
	}

	@Test
	void sendsNoMoreAttemptsWhenThePersistedCounterIsAlreadyExhausted() {
		// the application crashed right after the fifth attempt was registered
		this.store.seed(7L, 5, false);

		service(5).deliver(this.result);

		verifyNoInteractions(this.sender, this.procedures);
		verify(this.mailNotifier).notifyDeliveryFailure(eq(this.result), eq(5), any());
		assertThat(this.store.isExhausted(7L)).isTrue();
	}

	private ResultDeliveryService service(int maxAttempts) {
		TestGateProperties properties = new TestGateProperties();
		properties.getDelivery().setMaxAttempts(maxAttempts);
		properties.getDelivery().setBackoffMs(1);
		properties.getDelivery().setBackoffMultiplier(1.0);
		return new ResultDeliveryService(this.sender, this.procedures, this.store, this.mailNotifier, properties);
	}

	private static final class InMemoryDeliveryAttemptStore implements DeliveryAttemptStore {

		private final Map<Long, Integer> attempts = new ConcurrentHashMap<>();

		private final Set<Long> exhausted = ConcurrentHashMap.newKeySet();

		@Override
		public boolean isExhausted(long resultId) {
			return this.exhausted.contains(resultId);
		}

		@Override
		public int registerAttempt(long resultId) {
			return this.attempts.merge(resultId, 1, Integer::sum);
		}

		@Override
		public void recordFailure(long resultId, String error) {
			// not tracked by the fake
		}

		@Override
		public boolean markExhausted(long resultId) {
			return this.exhausted.add(resultId);
		}

		@Override
		public void markDelivered(long resultId) {
			this.attempts.remove(resultId);
			this.exhausted.remove(resultId);
		}

		int attempts(long resultId) {
			return this.attempts.getOrDefault(resultId, 0);
		}

		void seed(long resultId, int attempts, boolean exhausted) {
			this.attempts.put(resultId, attempts);
			if (exhausted) {
				this.exhausted.add(resultId);
			}
		}

	}

}
