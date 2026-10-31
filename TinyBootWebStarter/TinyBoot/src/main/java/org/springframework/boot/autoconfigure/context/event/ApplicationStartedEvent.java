package org.springframework.boot.autoconfigure.context.event;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * @author hch
 * @date 2026/10/29
 */
public class ApplicationStartedEvent extends SpringApplicationEvent{

	public ApplicationStartedEvent(
		SpringApplication application,
		String[] args,
		ConfigurableApplicationContext applicationContext
	) {
		super(application, args, applicationContext);
	}

}