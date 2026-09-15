package org.springframework.beans.factory;

import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/9/12
 */
public interface AutowireCapableBeanFactory extends BeanFactory {

	Object applyBeanPostProcessorsBeforeInitialization(Object existingBean, String beanName)
		throws BeansException;

	Object applyBeanPostProcessorsAfterInitialization(Object existingBean, String beanName)
		throws BeansException;

}
