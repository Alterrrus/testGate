package com.example.testgate.dao;

/**
 * One row returned by procedure2: a result of procedure1 that still has to be delivered.
 *
 * @param id identifier of the row, passed back to procedure3 after a successful delivery
 * @param requestId identifier of the original request
 * @param payload JSON document produced by procedure1
 */
public record ListenerResult(long id, String requestId, String payload) {
}
