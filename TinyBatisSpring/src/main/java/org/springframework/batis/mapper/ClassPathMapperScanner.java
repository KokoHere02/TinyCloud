package org.springframework.batis.mapper;

import java.util.LinkedHashSet;
import java.util.Objects;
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

	private final String sqlSessionTemplateBeanName;

	/** Preserve factory-only scanning for existing callers. */
	public ClassPathMapperScanner(
		BeanDefinitionRegistry registry, String sqlSessionFactoryBeanName) {
		this(registry, sqlSessionFactoryBeanName, null);
	}

	public ClassPathMapperScanner(
		BeanDefinitionRegistry registry, String sqlSessionFactoryBeanName, String sqlSessionTemplateBeanName) {
		super(registry);
		this.sqlSessionFactoryBeanName = sqlSessionFactoryBeanName;
		this.sqlSessionTemplateBeanName = sqlSessionTemplateBeanName;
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
				if (sqlSessionTemplateBeanName != null
					&& !sqlSessionTemplateBeanName.isBlank()) {
					definition.getPropertyValues().addPropertyValue(
						new PropertyValue(
							"sqlSessionTemplate",
							new BeanReference(sqlSessionTemplateBeanName)
						)
					);
				}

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
			String existingFactoryName =
				getReferenceName(existing, "sqlSessionFactory");

			String existingTemplateName =
				getReferenceName(existing, "sqlSessionTemplate");
			boolean sameFactory =
				sqlSessionFactoryBeanName.equals(existingFactoryName);
			boolean sameTemplate = Objects.equals(
				normalizeTemplateName(existingTemplateName),
				normalizeTemplateName(sqlSessionTemplateBeanName)
			);
			// 两项都匹配，才允许重复扫描。
			if (sameFactory && sameTemplate) {
				return;
			}
		}
		throw new BeansException(
			"Cannot register Mapper " + beanName
				+ " with SqlSessionFactory " + sqlSessionFactoryBeanName
				+ ": a conflicting bean definition already exists");
	}
	private String getReferenceName(
		BeanDefinition definition,
		String propertyName) {

		for (PropertyValue property :
			definition.getPropertyValues().getPropertyValueList()) {

			if (!propertyName.equals(property.getName())) {
				continue;
			}

			if (property.getValue() instanceof BeanReference reference) {
				return reference.getBeanName();
			}

			throw new BeansException(
				"Property '" + propertyName
					+ "' must be a BeanReference for repeated Mapper scanning"
			);
		}
		return null;
	}

	private String normalizeTemplateName(String name) {
		return name == null || name.isBlank() ? null : name;
	}

	@Override
	protected boolean isCandidateComponent(Class<?> type) {
		return type.isInterface() && !type.isAnnotation();
	}

}
