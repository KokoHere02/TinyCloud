package org.springframework.batis.annotation;

import org.springframework.batis.mapper.MapperScannerConfigurer;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;

/**
 * @author hch
 * @date 2026/10/14
 */
public class MapperScannerRegistrar implements ImportBeanDefinitionRegistrar {

	@Override
	public void registerBeanDefinitions(Class<?> importingClass, BeanDefinitionRegistry registry) {
		MapperScan[] scans = importingClass.getAnnotationsByType(MapperScan.class);
		if (scans.length == 0) {
			return;
		}
		for (int index = 0; index < scans.length; index++) {
			MapperScan scan = scans[index];

			String[] packages = scan.basePackages();
			if (packages.length == 0) {
				packages = new String[]{importingClass.getPackageName()};
			}
			String sessionFactoryRef = scan.sqlSessionFactoryRef();
			if (sessionFactoryRef == null || sessionFactoryRef.isBlank() ) {
				throw new BeansException("sqlSessionFactoryRef must not be blank");
			}

			BeanDefinition definition =
				new BeanDefinition(MapperScannerConfigurer.class);

			definition.getPropertyValues().addPropertyValue(
				new PropertyValue("basePackages", packages));

			definition.getPropertyValues().addPropertyValue(
				new PropertyValue(
					"sqlSessionFactoryBeanName",
					sessionFactoryRef));

			definition.getPropertyValues().addPropertyValue(
				new PropertyValue(
					"sqlSessionTemplateBeanName",
					scan.sqlSessionTemplateRef()));

			String beanName = importingClass.getName()
				+ ".mapperScannerConfigurer#" + index;

			registry.registerBeanDefinition(beanName, definition);
		}
	}

}