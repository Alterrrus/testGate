package com.example.testgate.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import org.slf4j.LoggerFactory;

/**
 * Captures the log events of one logger so tests can assert on what was written.
 */
public final class LogCapture extends AppenderBase<ILoggingEvent> {

	private final Class<?> type;

	private final List<ILoggingEvent> events = new CopyOnWriteArrayList<>();

	private LogCapture(Class<?> type) {
		this.type = type;
	}

	public static LogCapture attach(Class<?> type) {
		LogCapture capture = new LogCapture(type);
		capture.start();
		((Logger) LoggerFactory.getLogger(type)).addAppender(capture);
		return capture;
	}

	@Override
	protected void append(ILoggingEvent event) {
		this.events.add(event);
	}

	public boolean hasErrorContaining(String text) {
		return this.events.stream()
			.anyMatch(event -> event.getLevel() == Level.ERROR && event.getFormattedMessage().contains(text));
	}

	public List<ILoggingEvent> events() {
		return List.copyOf(this.events);
	}

	public void detach() {
		((Logger) LoggerFactory.getLogger(this.type)).detachAppender(this);
		stop();
	}

}
