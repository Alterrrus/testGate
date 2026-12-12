package com.example.testgate.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Feign client of the remote system that consumes the results of procedure1.
 */
@FeignClient(name = "resultSender", url = "${testgate.result-sender.url}")
public interface ResultSenderClient {

	@PostMapping(path = "/api/v1/results", consumes = "application/json")
	void send(@RequestBody OutboundResult result);

}
