package org.tiny.mq.broker.exception;

public class TopicNotFoundException extends RuntimeException {
	public TopicNotFoundException(String message) {
		super(message);
	}

	public TopicNotFoundException(String message, Throwable e) {
		super(message, e);
	}

}
