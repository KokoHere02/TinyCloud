package org.springframework.beans.factory;

import java.util.Map;

import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/9/12
 */
public interface ListableBeanFactory extends BeanFactory {

	<T> Map<String, T> getBeansOfType(Class<T> type) throws BeansException;
	
	String[] getBeanDefinitionsName();

}