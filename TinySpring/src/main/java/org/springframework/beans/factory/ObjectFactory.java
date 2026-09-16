package org.springframework.beans.factory;

import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/9/16
 */
public interface ObjectFactory<T> {

	T getObject() throws BeansException;
}
