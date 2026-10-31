package org.springframework.boot.autoconfigure.context.event;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * @author hch
 * @date 2026/10/29
 */
public class ApplicationReadyEvent extends SpringApplicationEvent {

	public ApplicationReadyEvent(
		SpringApplication application,
		String[] args,
		ConfigurableApplicationContext applicationContext
	) {
		super(application, args, applicationContext);
	}

}