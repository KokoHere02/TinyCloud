package org.springframework.beans;

import org.junit.Test;

import org.springframework.common.event.CustomEvent;
import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/9/17
 */
public class ContextClosedEventListener {

	@Test
	public void testEventListener() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:event-and-event-listener.xml");
		applicationContext.publishEvent(new CustomEvent(applicationContext));
		applicationContext.registerShutdownHook();
	}

}