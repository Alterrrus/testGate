package com.example.testgate.api;

import java.time.Instant;

/**
 * Answer of {@link RestCotroller1}: the request was accepted and queued for procedure1.
 */
public record AcceptedResponse(String requestId, String status, Instant acceptedAt) {
}
