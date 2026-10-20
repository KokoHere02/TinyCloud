package org.springframework.beans.factory.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.beans.factory.config.SingletonBeanRegistry;

/**
 * @author hch
 * @date 2026/9/9
 */
public class DefaultSingletonBeanRegistry implements SingletonBeanRegistry {

	// 一级缓存
	protected Map<String, Object> singletonObjects = new HashMap<>();

	// 二级缓存
	protected Map<String, Object> earlySingletonObjects = new HashMap<>();

	// 三级缓存
	protected Map<String, ObjectFactory<?>> singletonFactories = new HashMap<String, ObjectFactory<?>>();

	private final Map<String, DisposableBean> disposableBeans = new HashMap<>();

	@Override
	public Object getSingleton(String beanName) {
		return getSingleton(beanName, true);
	}

	public Object getSingleton(String beanName, boolean allowearlyreference) {
		Object singleObject = singletonObjects.get(beanName);
		if (singleObject == null) {
			singleObject = earlySingletonObjects.get(beanName);
			if (singleObject == null && allowearlyreference) {
				ObjectFactory<?> objectFactory = singletonFactories.get(beanName);
				if (objectFactory != null) {
					singleObject = objectFactory.getObject();
					earlySingletonObjects.put(beanName, singleObject);
					singletonFactories.remove(beanName);
				}

			}
		}
		return singleObject;
	}

	@Override
	public void addSingleton(String beanName, Object singletonObject) {
		singletonObjects.put(beanName, singletonObject); // 1
		earlySingletonObjects.remove(beanName); // 2
		singletonFactories.remove(beanName); // 3
	}

	protected void registerDisposableBean(String name, DisposableBean disposableBean) {
		disposableBeans.put(name, disposableBean);
	}

	protected void removeSingleton(String beanName) {
		singletonObjects.remove(beanName);
		earlySingletonObjects.remove(beanName);
		singletonFactories.remove(beanName);
	}

	protected void addSingletonFactory(String beanName, ObjectFactory<?> singletonFactory) {
		singletonFactories.put(beanName, singletonFactory);
	}

	public void destroySingletons() {
		ArrayList<String> beanNames = new ArrayList<>(disposableBeans.keySet());
		BeansException failure = null;
		for (String beanName : beanNames) {
			DisposableBean disposableBean = disposableBeans.remove(beanName);
			try {
				disposableBean.destroy();
			} catch (Exception | Error e) {
				BeansException beanFailure = new BeansException(
					"Destroy method on bean with name '" + beanName + "' threw an exception", e);
				if (failure == null) {
					failure = beanFailure;
				} else {
					failure.addSuppressed(beanFailure);
				}
			}
		}
		singletonObjects.clear();
		earlySingletonObjects.clear();
		singletonFactories.clear();
		if (failure != null) {
			throw failure;
		}
	}

}
