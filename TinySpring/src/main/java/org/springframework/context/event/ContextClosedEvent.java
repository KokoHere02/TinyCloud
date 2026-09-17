package org.springframework.context.event;

/**
 * @author hch
 * @date 2026/9/17
 */
public class ContextClosedEvent extends ApplicationContextEvent {

	public ContextClosedEvent(Object source) {
		super(source);
	}

}