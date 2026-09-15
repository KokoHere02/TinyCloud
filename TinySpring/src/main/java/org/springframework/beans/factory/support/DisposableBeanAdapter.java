package org.springframework.beans.factory.support;

import java.lang.reflect.Method;

import org.apache.commons.lang3.StringUtils;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;

/**
 * @author hch
 * @date 2026/9/14
 */
public class DisposableBeanAdapter implements DisposableBean {

	private Object bean;

	private String beanName;

	private String destroyMethodName;

	public DisposableBeanAdapter(Object bean, String beanName, String destroyMethodName) {
		this.bean = bean;
		this.beanName = beanName;
		this.destroyMethodName = destroyMethodName;
	}

	@Override
	public void destroy() throws Exception {
		if (bean instanceof DisposableBean) {
			((DisposableBean) bean).destroy();;
		}

		if (StringUtils.isNotBlank(destroyMethodName) && !( bean instanceof DisposableBean && "destroy".equals(this.destroyMethodName))) {
			Class<?> aClass = bean.getClass();
			Method destroyMethod = aClass.getMethod(destroyMethodName);
			if (destroyMethod == null) {
				throw new BeansException("Couldn't find a destroy method named '" + destroyMethodName + "' on bean with name '" + beanName + "'");
			}
			destroyMethod.invoke(bean);
		}

	}

}