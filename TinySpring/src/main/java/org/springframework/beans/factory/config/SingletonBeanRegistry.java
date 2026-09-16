package org.springframework.beans.factory.config;

/**
 * @author hch
 * @date 2026/9/9
 */
public interface SingletonBeanRegistry {

	Object getSingleton(String beanName);

	void addSingleton(String beanName, Object singletonObject);
}
