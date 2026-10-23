package org.springframework.batis.mapper;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;

/**
 * @author hch
 * @date 2026/10/9
 */
public class MapperScannerConfigurer implements BeanFactoryPostProcessor {

	private String[] basePackages;

	private String sqlSessionFactoryBeanName = "sqlSessionFactory";

	private String sqlSessionTemplateBeanName;

	public String[] getBasePackages() {
		return basePackages;
	}

	public void setBasePackages(String[] basePackages) {
		this.basePackages = basePackages;
	}

	public String getSqlSessionFactoryBeanName() {
		return sqlSessionFactoryBeanName;
	}

	public String getSqlSessionTemplateBeanName() {
		return sqlSessionTemplateBeanName;
	}

	public void setSqlSessionTemplateBeanName(String sqlSessionTemplateBeanName) {
		this.sqlSessionTemplateBeanName = sqlSessionTemplateBeanName;
	}

	public void setSqlSessionFactoryBeanName(String sqlSessionFactoryBeanName) {
		this.sqlSessionFactoryBeanName = sqlSessionFactoryBeanName;
	}

	@Override
	public void postProcessBeanFactory(
		ConfigurableListableBeanFactory beanFactory
	) throws BeansException {
		if (!(beanFactory instanceof BeanDefinitionRegistry registry)) {
			throw new BeansException("BeanFactory does not support registration");
		}
		if (basePackages == null || basePackages.length == 0) {
			throw new BeansException("Property 'basePackages' is required");
		}
		for (String basePackage : basePackages) {
			if (basePackage == null || basePackage.isBlank()) {
				throw new BeansException(
					"Property 'basePackages' must not contain blank packages");
			}
		}
		if (sqlSessionFactoryBeanName == null
			|| sqlSessionFactoryBeanName.isBlank()) {
			throw new BeansException(
				"Property 'sqlSessionFactoryBeanName' must not be blank");
		}


		new ClassPathMapperScanner(registry, sqlSessionFactoryBeanName, sqlSessionTemplateBeanName).doScan(basePackages);
	}

}