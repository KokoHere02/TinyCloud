package org.springframework.common.event;

import org.springframework.context.ApplicationListener;

/**
 * @author hch
 * @date 2026/9/17
 */
public class CustomEventListener implements ApplicationListener<CustomEvent> {

	@Override
	public void onApplicationEvent(CustomEvent event) {
		System.out.println(this.getClass().getName());
	}

}