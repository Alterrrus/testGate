package com.example.testgate.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.example.testgate.service.Procedure1Service;

class RestCotroller1Test {

	private final Procedure1Service procedure1Service = mock(Procedure1Service.class);

	private final RestCotroller1 controller = new RestCotroller1(this.procedure1Service);

	@Test
	void acceptsJsonAndHandsItOverToProcedure1() {
		byte[] body = "{\"customer\":\"ACME\",\"amount\":42}".getBytes(StandardCharsets.UTF_8);

		ResponseEntity<AcceptedResponse> response = this.controller.accept(body, "request-1");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
		assertThat(response.getHeaders().getFirst("X-Request-Id")).isEqualTo("request-1");
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().requestId()).isEqualTo("request-1");
		assertThat(response.getBody().status()).isEqualTo("ACCEPTED");
		verify(this.procedure1Service).submit("request-1", "{\"customer\":\"ACME\",\"amount\":42}");
	}

	@Test
	void generatesARequestIdWhenNoneIsSupplied() {
		ResponseEntity<AcceptedResponse> response = this.controller
			.accept("{\"amount\":1}".getBytes(StandardCharsets.UTF_8), null);

		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().requestId()).isNotBlank();
		verify(this.procedure1Service).submit(response.getBody().requestId(), "{\"amount\":1}");
	}

	@Test
	void keepsNonAsciiPayloadsIntact() {
		byte[] body = "{\"comment\":\"проверка\"}".getBytes(StandardCharsets.UTF_8);

		this.controller.accept(body, "request-cyrillic");

		verify(this.procedure1Service).submit("request-cyrillic", "{\"comment\":\"проверка\"}");
	}

	@Test
	void rejectsAnEmptyBody() {
		assertThatThrownBy(() -> this.controller.accept(new byte[0], "request-1"))
			.isInstanceOf(InvalidPayloadException.class);
	}

	@Test
	void rejectsABlankBody() {
		assertThatThrownBy(() -> this.controller.accept("   ".getBytes(StandardCharsets.UTF_8), "request-1"))
			.isInstanceOf(InvalidPayloadException.class);
	}

}
