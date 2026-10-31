package org.springframework.boot.autoconfigure.context.event;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * @author hch
 * @date 2026/10/29
 */
public class ApplicationFailedEvent extends SpringApplicationEvent{

	private final Throwable exception;

	public ApplicationFailedEvent(
		SpringApplication application,
		String[] args,
		ConfigurableApplicationContext context,
		Throwable exception
	) {
		super(application, args, context);
		this.exception = exception;
	}

	public Throwable getException() {
		return exception;
	}

}