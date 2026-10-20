package org.springframework.beans.factory.config;

import java.lang.reflect.Method;

import org.springframework.beans.PropertyValues;

/**
 * @author hch
 * @date 2026/9/9
 */
public class BeanDefinition {

	public static String SCOPE_SINGLETON = "singleton";

	public static String SCOPE_PROTOTYPE = "prototype";

	private Class beanClass;

	private PropertyValues propertyValues;

	private String initMethodName;

	private String scope = SCOPE_SINGLETON;

	private boolean lazyInit=false;

	private boolean singleton = true;

	private boolean prototype = false;

	private String destroyMethodName;

	private String factoryBeanName;

	private Method factoryMethod;

	private Class<?> factoryBeanObjectType;

	/** Product type metadata for factories whose generic type cannot be inferred. */
	public Class<?> getFactoryBeanObjectType() {
		return factoryBeanObjectType;
	}

	public void setFactoryBeanObjectType(Class<?> factoryBeanObjectType) {
		this.factoryBeanObjectType = factoryBeanObjectType;
	}

	public boolean isSingleton() {
		return this.singleton;
	}

	public boolean isPrototype() {
		return prototype;
	}

	public boolean isLazyInit() {
		return lazyInit;
	}

	public void setLazyInit(boolean lazyInit) {
		this.lazyInit = lazyInit;
	}

	public String getScope() {
		return scope;
	}

	public String getFactoryBeanName() {
		return factoryBeanName;
	}

	public void setFactoryBeanName(String factoryBeanName) {
		this.factoryBeanName = factoryBeanName;
	}

	public Method getFactoryMethod() {
		return factoryMethod;
	}

	public void setFactoryMethod(Method factoryMethod) {
		this.factoryMethod = factoryMethod;
	}

	public void setScope(String scope) {
		this.scope = scope;
		this.singleton = SCOPE_SINGLETON.equals(scope);
		this.prototype = SCOPE_PROTOTYPE.equals(scope);
	}

	public BeanDefinition(Class beanClass, PropertyValues propertyValues) {
		this.beanClass = beanClass;
		this.propertyValues = propertyValues != null ? propertyValues : new PropertyValues();
	}

	public BeanDefinition(Class beanClass) {
		this.beanClass = beanClass;
		this.propertyValues = new PropertyValues();
	}

	public void setBeanClass(Class beanClass) {
		this.beanClass = beanClass;
	}

	public String getInitMethodName() {
		return initMethodName;
	}

	public void setInitMethodName(String initMethodName) {
		this.initMethodName = initMethodName;
	}

	public String getDestroyMethodName() {
		return destroyMethodName;
	}

	public void setDestroyMethodName(String destroyMethodName) {
		this.destroyMethodName = destroyMethodName;
	}

	public Class getBeanClass() {
		return beanClass;
	}

	public PropertyValues getPropertyValues() {
		return propertyValues;
	}

	public void setPropertyValues(PropertyValues propertyValues) {
		this.propertyValues = propertyValues;
	}

}
