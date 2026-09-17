package org.springframework.testfixture.event;

import org.springframework.context.ApplicationEvent;

/**
 * @author hch
 * @date 2026/9/17
 */
public class CustomEvent extends ApplicationEvent {

	public CustomEvent(Object source) {
		super(source);
	}

}