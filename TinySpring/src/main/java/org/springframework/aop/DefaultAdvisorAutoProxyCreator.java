package org.springframework.aop;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;

import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * @author hch
 * @date 2026/9/20
 */
public class DefaultAdvisorAutoProxyCreator implements InstantiationAwareBeanPostProcessor, BeanFactoryAware {

	private DefaultListableBeanFactory beanFactory;
	private Set<Object> earlyProxyReferences = new HashSet<>();
	private boolean proxyTargetClass;

	@Override
	public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
		this.beanFactory = (DefaultListableBeanFactory) beanFactory;
	}

	public void setProxyTargetClass(boolean proxyTargetClass) {
		this.proxyTargetClass = proxyTargetClass;
	}

	protected Object wrapIfNecessary(Object bean, String beanName) {
		if (isInfrastructureClass(bean.getClass())) {
			return bean;
		}
		if (isAdviceCurrentlyInCreation()) {
			return bean;
		}

		List<PointcutAdvisor> advisors = new ArrayList<>();
		for (String name : beanFactory.getBeanNamesForType(PointcutAdvisor.class)) {
			// Creating an advisor may initialize its configuration and dependencies.
			// Those beans must not recursively request the same unfinished advisor.
			if (!beanFactory.isCurrentlyInCreation(name)) {
				advisors.add(beanFactory.getBean(name, PointcutAdvisor.class));
			}
		}
		try {
			ProxyFactory proxyFactory = new ProxyFactory();
			proxyFactory.setProxyTargetClass(this.proxyTargetClass);
			for (PointcutAdvisor advisor : advisors) {
				ClassFilter classFilter = advisor.getPointcut().getClassFilter();
				if (classFilter.matches(bean.getClass())) {
					TargetSource targetSource = new TargetSource(bean);
					proxyFactory.setMethodMatcher(advisor.getPointcut().getMethodMatcher());
					proxyFactory.setTargetSource(targetSource);
					proxyFactory.addAdvisor(advisor);
				}
			}
			if (!proxyFactory.getAdvisors().isEmpty()) {
				return proxyFactory.getProxy();
			}
		} catch (Exception e) {
			throw new BeansException("Error create proxy bean for: " + beanName, e);
		}
		return bean;
	}

	private boolean isInfrastructureClass(Class<?> clazz) {
		return FactoryBean.class.isAssignableFrom(clazz) ||
			Advice.class.isAssignableFrom(clazz) ||
			Pointcut.class.isAssignableFrom(clazz) ||
			Advisor.class.isAssignableFrom(clazz);
	}


	private boolean isAdviceCurrentlyInCreation() {
		for (String name : beanFactory.getBeanNamesForType(Advice.class)) {
			if (beanFactory.isCurrentlyInCreation(name)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public Object postProcessBeforeInstantiation(Class<?> beanClass, String beanName) throws BeansException {
		return null;
	}

	@Override
	public boolean postProcessAfterInstantiation(Object bean, String beanName) throws BeansException {
		return true;
	}

	@Override
	public PropertyValues postProcessPropertyValues(PropertyValues pvs, Object bean, String beanName) {
		return pvs;
	}

	@Override
	public Object postProcessBeforeInitialization(Object bean, String beanName) {
		return bean;
	}

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		if (!earlyProxyReferences.contains(beanName)) {
			return wrapIfNecessary(bean, beanName);
		}
		return bean;
	}

	@Override
	public Object getEarlyBeanReference(Object bean, String beanName) throws BeansException {
		earlyProxyReferences.add(beanName);
		return wrapIfNecessary(bean, beanName);
	}

}
