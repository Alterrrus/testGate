package com.example.testgate.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.testgate.client.OutboundResult;
import com.example.testgate.client.ResultSenderClient;
import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;
import com.example.testgate.dao.ProcedureDao;
import com.example.testgate.notify.FailureMailNotifier;
import com.example.testgate.registry.DeliveryAttemptStore;

/**
 * Delivers one procedure2 result to the remote receiver.
 *
 * <p>Flow: send through Feign, confirm with procedure3, done. Any failure is retried with a
 * growing backoff; once all attempts are used up, the result is marked as undeliverable and
 * a notification is sent by e-mail.</p>
 */
@Service
public class ResultDeliveryService {

	private static final Logger log = LoggerFactory.getLogger(ResultDeliveryService.class);

	private final ResultSenderClient resultSender;

	private final ProcedureDao procedures;

	private final DeliveryAttemptStore store;

	private final FailureMailNotifier mailNotifier;

	private final TestGateProperties.DeliverySettings settings;

	public ResultDeliveryService(ResultSenderClient resultSender, ProcedureDao procedures,
			DeliveryAttemptStore store, FailureMailNotifier mailNotifier, TestGateProperties properties) {
		this.resultSender = resultSender;
		this.procedures = procedures;
		this.store = store;
		this.mailNotifier = mailNotifier;
		this.settings = properties.getDelivery();
	}

	public void deliver(ListenerResult result) {
		long resultId = result.id();
		if (this.store.isExhausted(resultId)) {
			log.debug("skipping result {}: its delivery has already been exhausted", resultId);
			return;
		}

		Throwable lastFailure = null;
		while (true) {
			int attempt = this.store.registerAttempt(resultId);
			if (attempt > this.settings.getMaxAttempts()) {
				log.error("result {} has already used {} attempt(s), no further attempt is made", resultId,
						attempt - 1);
				reportExhausted(result, attempt - 1, lastFailure);
				return;
			}
			try {
				this.resultSender.send(new OutboundResult(resultId, result.requestId(), result.payload()));
				this.procedures.callProcedure3(resultId);
				clearStateAfterDelivery(result);
				log.info("result {} delivered and confirmed after {} attempt(s)", resultId, attempt);
				return;
			}
			catch (Exception failure) {
				lastFailure = failure;
				this.store.recordFailure(resultId, failure.toString());
				log.warn("delivery of result {} failed on attempt {}/{}: {}", resultId, attempt,
						this.settings.getMaxAttempts(), failure.toString());
				if (attempt >= this.settings.getMaxAttempts()) {
					reportExhausted(result, attempt, lastFailure);
					return;
				}
				if (!pauseBeforeRetry(attempt)) {
					log.warn("retries for result {} were interrupted, it stays in procedure2", resultId);
					return;
				}
			}
		}
	}

	private boolean pauseBeforeRetry(int attempt) {
		long delay = (long) Math.min(this.settings.getMaxBackoffMs(),
				this.settings.getBackoffMs() * Math.pow(this.settings.getBackoffMultiplier(), attempt - 1));
		try {
			Thread.sleep(delay);
			return true;
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	private void reportExhausted(ListenerResult result, int attempts, Throwable lastFailure) {
		if (this.store.markExhausted(result.id())) {
			log.error("result {} could not be delivered after {} attempt(s), sending a failure notification",
					result.id(), attempts);
			//this.mailNotifier.notifyDeliveryFailure(result, attempts, lastFailure);
		}
		else {
			log.debug("failure of result {} has already been reported", result.id());
		}
	}

	private void clearStateAfterDelivery(ListenerResult result) {
		try {
			this.store.markDelivered(result.id());
		}
		catch (Exception failure) {
			// The result is already confirmed with procedure3; a stale registry row only means a
			// possible redelivery after a restart, so nothing is retried here.
			log.error("result {} was delivered but its attempt state could not be cleared", result.id(), failure);
		}
	}

}
