package com.example.testgate.api;

/**
 * Raised when the caller sends an empty or blank JSON body.
 */
public class InvalidPayloadException extends RuntimeException {

	public InvalidPayloadException(String message) {
		super(message);
	}

}
