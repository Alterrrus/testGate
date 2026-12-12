package com.example.testgate.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;

class FailureMailNotifierTest {

	private final JavaMailSender mailSender = mock(JavaMailSender.class);

	private final ListenerResult result = new ListenerResult(7L, "request-7", "{\"status\":\"OK\"}");

	@Test
	void sendsTheNotificationWithTheDetailsOfTheFailedResult() {
		notifier(true, "first@example.com,second@example.com")
			.notifyDeliveryFailure(this.result, 5, new IllegalStateException("receiver is down"));

		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(this.mailSender).send(captor.capture());
		SimpleMailMessage message = captor.getValue();
		assertThat(message.getSubject()).contains("7").contains("5 attempt");
		assertThat(message.getTo()).containsExactly("first@example.com", "second@example.com");
		assertThat(message.getText()).contains("request-7").contains("status").contains("receiver is down");
	}

	@Test
	void doesNothingWhenNotificationsAreDisabled() {
		notifier(false, "ops@example.com").notifyDeliveryFailure(this.result, 5, null);

		verifyNoInteractions(this.mailSender);
	}

	private FailureMailNotifier notifier(boolean enabled, String recipients) {
		TestGateProperties properties = new TestGateProperties();
		properties.getMail().setEnabled(enabled);
		properties.getMail().setTo(recipients);
		properties.getMail().setFrom("testgate@example.com");
		return new FailureMailNotifier(this.mailSender, properties);
	}

}
