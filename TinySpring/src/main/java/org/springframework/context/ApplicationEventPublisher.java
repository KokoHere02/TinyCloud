package org.springframework.context;

/**
 * @author hch
 * @date 2026/9/17
 */
public interface ApplicationEventPublisher {

	void publishEvent(ApplicationEvent event);

}
