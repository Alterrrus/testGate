package com.example.testgate.service;

/**
 * Signals that procedure1 did not finish within the configured per-thread timeout.
 */
public class ProcedureTimeoutException extends RuntimeException {

	public ProcedureTimeoutException(String requestId, long timeoutMs) {
		super("procedure1 did not finish within " + timeoutMs + " ms for request " + requestId);
	}

}
