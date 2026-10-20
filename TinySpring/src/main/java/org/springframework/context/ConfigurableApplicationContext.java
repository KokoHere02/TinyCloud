package org.springframework.context;

import org.springframework.beans.BeansException;
import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/9/13
 */
public interface ConfigurableApplicationContext extends ApplicationContext {

	void setEnvironment(Environment environment);

	void refresh() throws BeansException;

	void close();

	void registerShutdownHook();
}
