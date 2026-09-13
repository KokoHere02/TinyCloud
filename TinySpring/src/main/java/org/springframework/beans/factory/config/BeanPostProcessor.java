package org.springframework.beans.factory.config;

/**
 * @author hch
 * @date 2026/9/13
 */
public interface BeanPostProcessor {

	Object postProcessBeforeInitialization(Object bean, String beanName);

	Object postProcessAfterInitialization(Object bean, String beanName);
}
