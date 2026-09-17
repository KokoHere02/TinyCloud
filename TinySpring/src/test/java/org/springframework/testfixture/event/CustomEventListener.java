package org.springframework.testfixture.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.context.ApplicationListener;

/**
 * @author hch
 * @date 2026/9/17
 */
public class CustomEventListener implements ApplicationListener<CustomEvent> {

	private final List<CustomEvent> events = new ArrayList<>();

	public List<CustomEvent> getEvents() {
		return Collections.unmodifiableList(events);
	}

	@Override
	public void onApplicationEvent(CustomEvent event) {
		events.add(event);
		System.out.println(this.getClass().getName());
	}

}