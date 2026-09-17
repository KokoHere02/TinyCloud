package org.springframework.testfixture.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;

/**
 * @author hch
 * @date 2026/9/17
 */
public class ContextClosedEventListener implements ApplicationListener<ContextClosedEvent> {

	private final List<ContextClosedEvent> events = new ArrayList<>();

	public List<ContextClosedEvent> getEvents() {
		return Collections.unmodifiableList(events);
	}

	@Override
	public void onApplicationEvent(ContextClosedEvent event) {
//		System.out.println(event);
		events.add(event);
		System.out.println(this.getClass().getName());
	}

}