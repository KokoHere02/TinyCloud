package org.springframework.beans.factory.support;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;

/**
 * @author hch
 * @date 2026/9/10
 */
public interface InstantiationStrategy {

	Object instantiation(BeanDefinition beanDefinition) throws BeansException;
}
