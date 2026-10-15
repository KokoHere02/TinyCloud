package org.springframework.batis.annotation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.batis.mapper.MapperScannerConfigurer;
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
		Set<String> packages = new LinkedHashSet<>();
		for (MapperScan mapperScan : scans) {
			String[] declaredPackages = mapperScan.basePackages();
			if (declaredPackages.length == 0) {
				packages.add(importingClass.getPackageName());
			} else {
				Collections.addAll(packages, declaredPackages);
			}
		}
		String[] basePackage = packages.toArray(new String[0]);
		if (basePackage.length == 0) {
			basePackage = new String[]{importingClass.getPackageName()};
		}
		BeanDefinition definition =
			new BeanDefinition(MapperScannerConfigurer.class);

		definition.getPropertyValues().addPropertyValue(
			new PropertyValue("basePackages", basePackage));

		registry.registerBeanDefinition(
			importingClass.getName() + ".mapperScannerConfigurer",
			definition);
	}

}