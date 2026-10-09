package org.springframework.batis.mapper;

import java.util.Set;

import org.batis.annotations.Mapper;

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

	public ClassPathMapperScanner(BeanDefinitionRegistry registry) {
		super(registry);
	}

	@Override
	public void doScan(String... basePackages) {
		BeanDefinitionRegistry registry = getRegistry();
		for (String basePackage : basePackages) {
			Set<Class<?>> classes = scan(basePackage, Mapper.class);
			for (Class<?> clazz : classes) {
				BeanDefinition definition = new BeanDefinition(MapperFactoryBean.class);
				definition.getPropertyValues().addPropertyValue(
					new PropertyValue("mapperInterface", clazz));
				definition.getPropertyValues().addPropertyValue(
					new PropertyValue(
						"sqlSessionFactory",
						new BeanReference("sqlSessionFactory")
					)
				);
				registry.registerBeanDefinition(
					clazz.getName(),
					definition
				);
			}
		}
	}

	@Override
	protected boolean isCandidateComponent(Class<?> type) {
		return type.isInterface() && !type.isAnnotation();
	}

}