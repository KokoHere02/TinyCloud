package org.springframework.beans.factory;

/**
 * @author hch
 * @date 2026/9/13
 */
public interface FactoryBean<T> {
	
	T getObject() throws Exception;

	boolean isSingleton();

	Class<?> getObjectType();

}