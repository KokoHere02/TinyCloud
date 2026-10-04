package org.springframework.beans.factory.support;

import java.lang.reflect.Constructor;

import net.sf.cglib.proxy.Enhancer;
import net.sf.cglib.proxy.MethodInterceptor;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;

/**
 * @author hch
 * @date 2026/9/10
 */
public class CglibSubclassingInstantiationStrategy implements InstantiationStrategy{

	@Override
	public Object instantiation(BeanDefinition beanDefinition) throws BeansException {
		Enhancer enhancer = new Enhancer();
		enhancer.setSuperclass(beanDefinition.getBeanClass());
		enhancer.setCallback((MethodInterceptor) (obj, method, argsTemp, proxy) -> proxy.invokeSuper(obj, argsTemp));
		return enhancer.create();
	}

	@Override
	public Object instantiation(
		BeanDefinition beanDefinition,
		Constructor<?> constructor,
		Object[] arguments
	) throws BeansException {
		Enhancer enhancer = new Enhancer();
		enhancer.setSuperclass(beanDefinition.getBeanClass());
		enhancer.setCallback((MethodInterceptor) (obj, method, argsTemp, proxy) -> proxy.invokeSuper(obj, argsTemp));
		return enhancer.create(constructor.getParameterTypes(), arguments);
	}

}