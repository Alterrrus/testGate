package com.example.testgate.client;

/**
 * Result of procedure1 as it is sent to the remote receiver.
 */
public record OutboundResult(long id, String requestId, String payload) {
}
