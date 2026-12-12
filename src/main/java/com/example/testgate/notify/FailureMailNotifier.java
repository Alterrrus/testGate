package com.example.testgate.notify;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.example.testgate.config.TestGateProperties;
import com.example.testgate.dao.ListenerResult;

/**
 * Sends the "result could not be delivered" notification through the mail API.
 */
@Component
public class FailureMailNotifier {

	private static final Logger log = LoggerFactory.getLogger(FailureMailNotifier.class);

	private final JavaMailSender mailSender;

	private final TestGateProperties.MailSettings settings;

	public FailureMailNotifier(JavaMailSender mailSender, TestGateProperties properties) {
		this.mailSender = mailSender;
		this.settings = properties.getMail();
	}

	public void notifyDeliveryFailure(ListenerResult result, int attempts, Throwable lastFailure) {
		String[] recipients = StringUtils.commaDelimitedListToStringArray(
				this.settings.getTo() == null ? "" : this.settings.getTo());
		if (!this.settings.isEnabled() || recipients.length == 0) {
			log.warn("mail notifications are disabled, result {} was not delivered after {} attempt(s)",
					result.id(), attempts);
			return;
		}
		try {
			SimpleMailMessage message = new SimpleMailMessage();
			message.setFrom(this.settings.getFrom());
			message.setTo(recipients);
			message.setSubject("[testGate] result " + result.id() + " could not be delivered after " + attempts
					+ " attempt(s)");
			message.setText("""
					Result id:  %d
					Request id: %s
					Attempts:   %d
					Last error: %s

					Payload:
					%s
					""".formatted(result.id(), result.requestId(), attempts,
					lastFailure == null ? "unknown" : lastFailure.toString(), result.payload()));
			this.mailSender.send(message);
			log.info("failure notification for result {} sent to {}", result.id(), String.join(",", recipients));
		}
		catch (Exception mailFailure) {
			log.error("could not send the failure notification for result {}", result.id(), mailFailure);
		}
	}

}
