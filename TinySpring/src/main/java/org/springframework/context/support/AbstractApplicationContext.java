package org.springframework.context.support;

import java.util.Map;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.SimpleApplicationEventMultiaster;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * @author hch
 * @date 2026/9/13
 */
public abstract class AbstractApplicationContext extends DefaultResourceLoader implements ConfigurableApplicationContext {

	public static final String APPLICATION_EVENT_MULTICASTER_BEAN_NAME = "applicationEventMulticaster";

	public static final String CONVERSION_SERVICE_BEAN_NAME = "conversionService";

	public AbstractApplicationContext() {
	}

	@Override
	public void refresh() throws BeansException {
		refreshBeanFactory();
		ConfigurableListableBeanFactory beanFactory = getBeanFactory();

		beanFactory.addBeanPostProcessor(new ApplicationContextAwareProcessor(this));

		invokeBeanFactoryPostProcessors(beanFactory);

		registerBeanPostProcessors(beanFactory);

		initApplicationEventMulticaster();

		registerListeners();

		finishBeanFactoryInitialization(beanFactory);

		finishRefresh();
	}

	protected abstract void refreshBeanFactory() throws BeansException;

	public abstract ConfigurableListableBeanFactory getBeanFactory();

	protected void invokeBeanFactoryPostProcessors(ConfigurableListableBeanFactory beanFactory) {
		Map<String, BeanFactoryPostProcessor> beansOfType = beanFactory.getBeansOfType(BeanFactoryPostProcessor.class);
		for (BeanFactoryPostProcessor beanFactoryPostProcessor : beansOfType.values()) {
			beanFactoryPostProcessor.postProcessBeanFactory(beanFactory);
		}
	}

	protected void registerBeanPostProcessors(ConfigurableListableBeanFactory beanFactory) {
		Map<String, BeanPostProcessor> beansOfType = beanFactory.getBeansOfType(BeanPostProcessor.class);
		for (BeanPostProcessor postProcessor : beansOfType.values()) {
			beanFactory.addBeanPostProcessor(postProcessor);
		}
	}

	// 事件初始化
	protected void initApplicationEventMulticaster() {
		ConfigurableListableBeanFactory beanFactory = getBeanFactory();
		SimpleApplicationEventMultiaster simpleApplicationEventMultiaster = new SimpleApplicationEventMultiaster(beanFactory);
		beanFactory.addSingleton(APPLICATION_EVENT_MULTICASTER_BEAN_NAME, simpleApplicationEventMultiaster);
	}

	//注册监听事件
	protected void registerListeners() {
	}

	protected void finishRefresh() {
	}

	protected void finishBeanFactoryInitialization(ConfigurableListableBeanFactory beanFactory) {
		if (beanFactory.containsBean(CONVERSION_SERVICE_BEAN_NAME)) {
			Object convertService = beanFactory.getBean(CONVERSION_SERVICE_BEAN_NAME);
			if (convertService instanceof ConversionService) {
				beanFactory.setConversionService((ConversionService) convertService);
			}
		}
		beanFactory.preInstantiateSingletons();
	}

	@Override
	public <T> Map<String, T> getBeansOfType(Class<T> type) throws BeansException {
		return getBeanFactory().getBeansOfType(type);
	}

	@Override
	public String[] getBeanDefinitionsName() {
		return getBeanFactory().getBeanDefinitionsName();
	}

	@Override
	public boolean containsBean(String name) {
		return getBeanFactory().containsBean(name);
	}

	@Override
	public Object getBean(String name) {
		return getBeanFactory().getBean(name);
	}

	@Override
	public <T> T getBean(String name, Class<T> clazz) {
		return getBeanFactory().getBean(name, clazz);
	}

	@Override
	public <T> T getBean(Class<T> clazz) {
		return getBeanFactory().getBean(clazz);
	}

	@Override
	public void close() {
		doClose();
	}

	@Override
	public void registerShutdownHook() {
		Thread shutdownHook = new Thread() {
			public void run() {
				doClose();
			}
		};
		Runtime.getRuntime().addShutdownHook(shutdownHook);
	}

	protected void doClose() {
		destroyBeans();
	}

	protected void destroyBeans() {
		getBeanFactory().destroySingletons();
	}

}