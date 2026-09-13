package org.springframework.beans.factory;

/**
 * bean容器
 *
 * @author hch
 * @date 2026/9/9
 */
public interface BeanFactory {

	Object getBean(String name);

	<T> T getBean(String name, Class<T> clazz);

	<T> T getBean(Class<T> clazz);

	boolean containsBean(String name);

}