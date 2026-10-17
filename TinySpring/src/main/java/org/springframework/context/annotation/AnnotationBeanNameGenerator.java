package org.springframework.context.annotation;

import java.beans.Introspector;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeansException;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;

/** Shared naming rules for explicitly registered, scanned and imported classes. */
public final class AnnotationBeanNameGenerator {

	private AnnotationBeanNameGenerator() {
	}

	public static String generateBeanName(Class<?> beanClass) {
		ControllerAdvice advice = beanClass.getAnnotation(ControllerAdvice.class);
		if (advice != null && StringUtils.isNotBlank(advice.value())) {
			return validateName(advice.value(), beanClass);
		}
		Controller controller = beanClass.getAnnotation(Controller.class);
		if (controller != null && StringUtils.isNotBlank(controller.value())) {
			return validateName(controller.value(), beanClass);
		}
		Component component = beanClass.getAnnotation(Component.class);
		if (component != null && StringUtils.isNotBlank(component.value())) {
			return validateName(component.value(), beanClass);
		}
		Configuration configuration = beanClass.getAnnotation(Configuration.class);
		if (configuration != null && StringUtils.isNotBlank(configuration.value())) {
			return validateName(configuration.value(), beanClass);
		}
		return Introspector.decapitalize(beanClass.getSimpleName());
	}

	private static String validateName(String name, Class<?> beanClass) {
		if (name.startsWith("&")) {
			throw new BeansException("Bean name must not start with '&': "
				+ name + " on " + beanClass.getName());
		}
		return name;
	}
}
