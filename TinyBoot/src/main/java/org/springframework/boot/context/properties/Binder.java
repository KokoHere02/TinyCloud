package org.springframework.boot.context.properties;

import java.beans.BeanInfo;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Objects;

import org.springframework.beans.BeansException;
import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/10/23
 */
public class Binder {

	private final Environment environment;

	public Binder(Environment environment) {
		this.environment = environment;
	}

	public void bind(String prefix, Object target) {
		Objects.requireNonNull(prefix, "prefix must not be null");
		Objects.requireNonNull(target, "target must not be null");
		BeanInfo beanInfo;
		try {
			beanInfo = Introspector.getBeanInfo(target.getClass(), Object.class);
		} catch (IntrospectionException e) {
			throw new BeansException(
				"Cannot inspect configuration class: "
					+ target.getClass().getName(),
				e);
		}
		for (PropertyDescriptor property : beanInfo.getPropertyDescriptors()) {
			Method setter = property.getWriteMethod();
			if (setter == null) {
				continue;
			}
			String propertyName = toKebabCase(property.getName());
			String key = prefix.isEmpty() ? propertyName : prefix + "." + propertyName;
			Class<?> propertyType = property.getPropertyType();
			try {
				Object value = environment.getProperty(key, propertyType);
				if (value == null) {
					continue;
				}
				setter.invoke(target, value);
			} catch (ReflectiveOperationException | RuntimeException ex) {
				Throwable cause =
					ex instanceof InvocationTargetException invocation
						? invocation.getTargetException()
						: ex;

				throw new BeansException(
					"Failed to bind property '" + key
						+ "' to "
						+ target.getClass().getName()
						+ "." + property.getName()
						+ " of type " + propertyType.getName(),
					cause);
			}

		}
	}

	private String toKebabCase(String name) {
		return name
			.replaceAll("([A-Z]+)([A-Z][a-z])", "$1-$2")
			.replaceAll("([a-z0-9])([A-Z])", "$1-$2")
			.toLowerCase(Locale.ROOT);
	}

}