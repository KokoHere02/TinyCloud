package org.springframework.context.event;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;

/**
 * @author hch
 * @date 2026/9/16
 */
public class SimpleApplicationEventMulticaster extends AbstractApplicationEventMulticaster{

	public SimpleApplicationEventMulticaster(BeanFactory beanFactory) {
		this.setBeanFactory(beanFactory);
	}

	@Override
	public void multicastEvent(ApplicationEvent event) {
		for (ApplicationListener<ApplicationEvent> applicationListener : applicationListeners) {
			if (supportEvent(applicationListener, event)) {
				applicationListener.onApplicationEvent(event);
			}
		}
	}

	protected boolean supportEvent(ApplicationListener<ApplicationEvent> applicationListener, ApplicationEvent event) {
		Type type = applicationListener.getClass().getGenericInterfaces()[0];
		Type typeArgument = ((ParameterizedType) type).getActualTypeArguments()[0];
		String className = typeArgument.getTypeName();
		Class<?> eventClassName;

		try {
			eventClassName = Class.forName(className);
		} catch (ClassNotFoundException e) {
			throw new BeansException("wrong event class name: " + className);
		}
		return eventClassName.isAssignableFrom(event.getClass());
	}

}