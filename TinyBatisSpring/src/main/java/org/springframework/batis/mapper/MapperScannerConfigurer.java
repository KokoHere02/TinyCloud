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

	public String[] getBasePackages() {
		return basePackages;
	}

	public void setBasePackages(String[] basePackages) {
		this.basePackages = basePackages;
	}

	public String getSqlSessionFactoryBeanName() {
		return sqlSessionFactoryBeanName;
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

		new ClassPathMapperScanner(registry, sqlSessionFactoryBeanName).doScan(basePackages);
	}

}