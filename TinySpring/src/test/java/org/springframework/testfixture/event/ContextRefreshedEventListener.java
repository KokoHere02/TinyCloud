package org.springframework.testfixture.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

/**
 * @author hch
 * @date 2026/9/17
 */
public class ContextRefreshedEventListener implements ApplicationListener<ContextRefreshedEvent> {

	private final List<ContextRefreshedEvent> events = new ArrayList<>();

	public List<ContextRefreshedEvent> getEvents() {
		return Collections.unmodifiableList(events);
	}

	@Override
	public void onApplicationEvent(ContextRefreshedEvent event) {
		events.add(event);
		System.out.println(this.getClass().getName());
	}

}