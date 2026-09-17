package org.springframework.context.event;

import org.junit.Test;

import org.springframework.testfixture.event.CustomEvent;
import org.springframework.testfixture.event.CustomEventListener;
import org.springframework.testfixture.event.ContextClosedEventListener;
import org.springframework.testfixture.event.ContextRefreshedEventListener;
import org.springframework.context.support.ClassPathXmlApplicationContext;

import static org.junit.Assert.*;

/**
 * @author hch
 * @date 2026/9/17
 */
public class ApplicationEventTest {

	@Test
	public void shouldDispatchRefreshCustomAndCloseEventsToMatchingListeners() {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:context/application-events.xml");
		ContextClosedEventListener closed;
		try {
			ContextRefreshedEventListener refreshed = applicationContext.getBean("ContextRefreshedEventListener", ContextRefreshedEventListener.class);
			CustomEventListener custom = applicationContext.getBean("CustomEventListener", CustomEventListener.class);
			closed = applicationContext.getBean("ContextClosedEventListener", ContextClosedEventListener.class);

			assertEquals(1, refreshed.getEvents().size());
			assertSame(applicationContext, refreshed.getEvents().get(0).getApplicationContext());
			assertTrue(custom.getEvents().isEmpty());
			assertTrue(closed.getEvents().isEmpty());

			CustomEvent event = new CustomEvent(applicationContext);
			applicationContext.publishEvent(event);
			assertEquals(1, custom.getEvents().size());
			assertSame(event, custom.getEvents().get(0));
			assertEquals(1, refreshed.getEvents().size());
			assertTrue(closed.getEvents().isEmpty());
		} finally {
			applicationContext.close();
		}
		assertEquals(1, closed.getEvents().size());
		assertSame(applicationContext, closed.getEvents().get(0).getApplicationContext());
	}

}
