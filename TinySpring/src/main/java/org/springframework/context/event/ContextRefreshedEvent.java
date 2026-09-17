package org.springframework.context.event;

/**
 * @author hch
 * @date 2026/9/17
 */
public class ContextRefreshedEvent extends ApplicationContextEvent {

	public ContextRefreshedEvent(Object source) {
		super(source);
	}

}