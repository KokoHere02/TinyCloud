package org.springframework.context;

import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/9/13
 */
public interface ConfigurableApplicationContext extends ApplicationContext {

	void refresh() throws BeansException;

	void close();

	void registerShutdownHook();
}
