package com.example.testgate.api;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.testgate.service.Procedure1Service;

/**
 * Entry point of the service: accepts a JSON document and hands it over to procedure1.
 *
 * <p>The payload is passed through verbatim, so the contract of the document is owned by
 * procedure1 and not by this service. The HTTP call only enqueues the work and returns
 * {@code 202 Accepted}; the actual procedure1 call happens on a worker thread that is
 * protected by a timeout.</p>
 */
@RestController
@RequestMapping(path = "/api/v1/requests", produces = "application/json")
public class RestCotroller1 {

	private static final Logger log = LoggerFactory.getLogger(RestCotroller1.class);

	private final Procedure1Service procedure1Service;

	public RestCotroller1(Procedure1Service procedure1Service) {
		this.procedure1Service = procedure1Service;
	}

	@PostMapping(consumes = "application/json")
	public ResponseEntity<AcceptedResponse> accept(@RequestBody(required = false) byte[] body,
			@RequestHeader(name = "X-Request-Id", required = false) String requestIdHeader) {
		if (body == null || body.length == 0) {
			throw new InvalidPayloadException("request body must contain a JSON document");
		}
		String payload = new String(body, StandardCharsets.UTF_8);
		if (payload.isBlank()) {
			throw new InvalidPayloadException("request body must contain a non-blank JSON document");
		}
		String requestId = (requestIdHeader == null || requestIdHeader.isBlank()) ? UUID.randomUUID().toString()
				: requestIdHeader.strip();
		this.procedure1Service.submit(requestId, payload);
		log.info("accepted request {} ({} bytes) for procedure1", requestId, body.length);
		return ResponseEntity.accepted()
			.header("X-Request-Id", requestId)
			.body(new AcceptedResponse(requestId, "ACCEPTED", Instant.now()));
	}

}
