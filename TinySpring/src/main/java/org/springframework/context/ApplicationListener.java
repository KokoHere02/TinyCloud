package org.springframework.context;

import java.util.EventListener;

/**
 * @author hch
 * @date 2026/9/16
 */
public interface ApplicationListener<E extends ApplicationEvent> extends EventListener {

	void onApplicationEvent(E event);
}
