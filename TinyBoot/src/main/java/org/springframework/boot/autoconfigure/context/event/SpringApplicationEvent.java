package org.springframework.boot.autoconfigure.context.event;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * @author hch
 * @date 2026/10/29
 */
public abstract class SpringApplicationEvent extends ApplicationEvent {

	private final String[] args;
	private final ConfigurableApplicationContext applicationContext;

	protected SpringApplicationEvent(
		SpringApplication application,
		String[] args,
		ConfigurableApplicationContext applicationContext) {

		super(application);
		this.args = args.clone();
		this.applicationContext = applicationContext;
	}

	public String[] getArgs() {
		return args.clone();
	}

	public ConfigurableApplicationContext getApplicationContext() {
		return applicationContext;
	}

}