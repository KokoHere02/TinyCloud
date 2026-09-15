package org.springframework.beans.factory;

import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/9/15
 */
public interface BeanFactoryAware extends Aware{

	void setBeanFactory(BeanFactory beanFactory) throws BeansException;

}
