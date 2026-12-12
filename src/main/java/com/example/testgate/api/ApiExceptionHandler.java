package com.example.testgate.api;

import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Translates infrastructure failures of the intake endpoint into proper HTTP responses.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(InvalidPayloadException.class)
	public ResponseEntity<ProblemDetail> handleInvalidPayload(InvalidPayloadException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
		problem.setTitle("Invalid request payload");
		return ResponseEntity.badRequest().body(problem);
	}

	@ExceptionHandler(RejectedExecutionException.class)
	public ResponseEntity<ProblemDetail> handleSaturatedPool(RejectedExecutionException exception) {
		log.error("procedure1 worker pool is saturated, request was rejected", exception);
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"procedure1 worker pool is saturated, please retry later");
		problem.setTitle("Service Unavailable");
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
	}

}
