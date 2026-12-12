package com.example.testgate.service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;
import com.example.testgate.dao.ProcedureDao;

/**
 * Polls procedure2 (the listener) on a schedule and processes every returned result on the
 * listener worker pool, so the delivery of one result never blocks the delivery of another.
 */
@Component
@ConditionalOnProperty(prefix = "testgate.listener", name = "enabled", havingValue = "true",
		matchIfMissing = true)
public class Procedure2Poller {

	private static final Logger log = LoggerFactory.getLogger(Procedure2Poller.class);

	private final ProcedureDao procedures;

	private final ResultDeliveryService deliveryService;

	private final Executor executor;

	private final TestGateProperties.ListenerSettings settings;

	private final AtomicBoolean polling = new AtomicBoolean();

	private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

	public Procedure2Poller(ProcedureDao procedures, ResultDeliveryService deliveryService,
			@Qualifier("listenerExecutor") Executor executor, TestGateProperties properties) {
		this.procedures = procedures;
		this.deliveryService = deliveryService;
		this.executor = executor;
		this.settings = properties.getListener();
	}

	@Scheduled(fixedDelayString = "${testgate.listener.poll-interval-ms:5000}",
			initialDelayString = "${testgate.listener.initial-delay-ms:10000}")
	public void poll() {
		if (!this.polling.compareAndSet(false, true)) {
			log.debug("previous poll of procedure2 is still running, skipping this tick");
			return;
		}
		try {
			List<ListenerResult> results = this.procedures.callProcedure2(this.settings.getBatchSize());
			if (results.isEmpty()) {
				log.trace("procedure2 returned no results");
				return;
			}
			log.debug("procedure2 returned {} result(s)", results.size());
			for (ListenerResult result : results) {
				dispatch(result);
			}
		}
		catch (Exception failure) {
			log.error("polling procedure2 failed", failure);
		}
		finally {
			this.polling.set(false);
		}
	}

	private void dispatch(ListenerResult result) {
		if (!this.inFlight.add(result.id())) {
			log.debug("result {} is already being processed", result.id());
			return;
		}
		try {
			this.executor.execute(() -> process(result));
		}
		catch (RejectedExecutionException rejected) {
			this.inFlight.remove(result.id());
			log.warn("listener pool rejected result {}, it will be picked up by the next poll", result.id());
		}
	}

	private void process(ListenerResult result) {
		try {
			this.deliveryService.deliver(result);
		}
		catch (Exception failure) {
			log.error("unexpected error while processing result {}", result.id(), failure);
		}
		finally {
			this.inFlight.remove(result.id());
		}
	}

}
