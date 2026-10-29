package org.springframework.context.event;

import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.Map;

import org.apache.commons.lang3.reflect.TypeUtils;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;

/**
 * @author hch
 * @date 2026/9/16
 */
public class SimpleApplicationEventMulticaster extends AbstractApplicationEventMulticaster{

	public SimpleApplicationEventMulticaster() {
	}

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
		Class<?> listenerClass = applicationListener.getClass();
		Map<TypeVariable<?>, Type> arguments =
			TypeUtils.getTypeArguments(listenerClass, ApplicationListener.class);
		Type eventType = arguments == null ? null : TypeUtils.unrollVariables(
			arguments, ApplicationListener.class.getTypeParameters()[0]);
		Class<?> eventClass = eventType == null ? null : TypeUtils.getRawType(eventType, listenerClass);
		if (eventClass == null || !ApplicationEvent.class.isAssignableFrom(eventClass)) {
			throw new BeansException("Cannot determine event type for listener " + listenerClass.getName()
				+ "; declare a concrete ApplicationListener event type");
		}
		return eventClass.isInstance(event);
	}

}
