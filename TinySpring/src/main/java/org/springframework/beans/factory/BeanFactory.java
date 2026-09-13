package org.springframework.beans.factory;

/**
 * bean容器
 *
 * @author hch
 * @date 2026/9/9
 */
public interface BeanFactory {

	Object getBean(String name) throws InstantiationException, IllegalAccessException;

	boolean containsBean(String name);

}