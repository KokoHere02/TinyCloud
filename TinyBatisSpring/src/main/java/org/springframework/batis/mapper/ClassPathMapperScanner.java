package org.springframework.batis.mapper;

import java.util.LinkedHashSet;
import java.util.Set;

import org.batis.annotations.Mapper;

import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;

/**
 * @author hch
 * @date 2026/10/9
 */
public class ClassPathMapperScanner extends ClassPathBeanDefinitionScanner {

	private final String sqlSessionFactoryBeanName;

	public ClassPathMapperScanner(BeanDefinitionRegistry registry, String sqlSessionFactoryBeanName) {
		super(registry);
		this.sqlSessionFactoryBeanName = sqlSessionFactoryBeanName;
	}

	@Override
	public Set<String> doScan(String... basePackages) {
		Set<String> scannedNames = new LinkedHashSet<>();
		BeanDefinitionRegistry registry = getRegistry();
		for (String basePackage : basePackages) {
			Set<Class<?>> classes = scan(basePackage, Mapper.class);
			for (Class<?> clazz : classes) {
				String beanName = clazz.getName();
				scannedNames.add(beanName);
				if (registry.containsBeanDefinition(beanName)) {
					checkCompatibleMapper(registry, beanName);
					if (registry.getBeanDefinition(beanName).getFactoryBeanObjectType() == null) {
						registry.getBeanDefinition(beanName).setFactoryBeanObjectType(clazz);
					}
					continue;
				}
				BeanDefinition definition = new BeanDefinition(MapperFactoryBean.class);
				definition.setFactoryBeanObjectType(clazz);
				definition.getPropertyValues().addPropertyValue(
					new PropertyValue("mapperInterface", clazz));
				definition.getPropertyValues().addPropertyValue(
					new PropertyValue(
						"sqlSessionFactory",
						new BeanReference(sqlSessionFactoryBeanName)
					)
				);
				registry.registerBeanDefinition(
					clazz.getName(),
					definition
				);
			}
		}
		return scannedNames;
	}

	private void checkCompatibleMapper(BeanDefinitionRegistry registry, String beanName) {
		BeanDefinition existing = registry.getBeanDefinition(beanName);

		if (existing.getBeanClass() == MapperFactoryBean.class) {
			for (PropertyValue property :
				existing.getPropertyValues().getPropertyValueList()) {

				if ("sqlSessionFactory".equals(property.getName())
					&& property.getValue() instanceof BeanReference reference
					&& sqlSessionFactoryBeanName.equals(reference.getBeanName())) {
					return;
				}
			}
		}
		throw new BeansException(
			"Cannot register Mapper " + beanName
				+ " with SqlSessionFactory " + sqlSessionFactoryBeanName
				+ ": a conflicting bean definition already exists");
	}

	@Override
	protected boolean isCandidateComponent(Class<?> type) {
		return type.isInterface() && !type.isAnnotation();
	}

}
