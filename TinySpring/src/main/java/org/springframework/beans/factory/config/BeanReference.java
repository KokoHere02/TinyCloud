package org.springframework.beans.factory.config;

/**
 * @author hch
 * @date 2026/9/11
 */
public class BeanReference {

	private final String beanName;

	public BeanReference(String beanName) {
		this.beanName = beanName;
	}

	public String getBeanName() {
		return beanName;
	}

}