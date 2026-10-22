package org.springframework.context.support;

import java.util.Map;
import java.util.Objects;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventMulticaster;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ConfigurationClassParser;
import org.springframework.context.annotation.DefaultConditionContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.SimpleApplicationEventMulticaster;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * @author hch
 * @date 2026/9/13
 */
public abstract class AbstractApplicationContext extends DefaultResourceLoader implements ConfigurableApplicationContext {

	public static final String APPLICATION_EVENT_MULTICASTER_BEAN_NAME = "applicationEventMulticaster";

	public static final String CONVERSION_SERVICE_BEAN_NAME = "conversionService";

	private ApplicationEventMulticaster applicationEventMulticaster;
	private final Object lifecycleMonitor = new Object();
	private boolean active;
	private boolean closed;
	private Thread shutdownHook;
	private volatile Environment environment = new StandardEnvironment();

	public AbstractApplicationContext() {
	}

	@Override
	public Environment getEnvironment() {
		return environment;
	}

	/** Configure the environment before refreshing the context. */
	@Override
	public void setEnvironment(Environment environment) {
		Objects.requireNonNull(environment, "Environment must not be null");
		synchronized (lifecycleMonitor) {
			if (active) {
				throw new IllegalStateException("Environment must be configured before refresh");
			}
			this.environment = environment;
		}
	}

	@Override
	public void refresh() throws BeansException {
		synchronized (lifecycleMonitor) {
			if (active) {
				close();
			}
			closed = false;
			applicationEventMulticaster = null;
			try {
				refreshContext();
			} catch (RuntimeException | Error failure) {
				active = false;
				try {
					close();
				} catch (RuntimeException | Error cleanupFailure) {
					if (failure != cleanupFailure) {
						failure.addSuppressed(cleanupFailure);
					}
				}
				throw failure;
			}
		}
	}

	private void refreshContext() {
		refreshBeanFactory();
		ConfigurableListableBeanFactory beanFactory = getBeanFactory();

		if (beanFactory.getConversionService() == null) {
			beanFactory.setConversionService(
				new DefaultConversionService());
		}
		beanFactory.addBeanPostProcessor(new ApplicationContextAwareProcessor(this));

		processConfigurationImports(beanFactory);

		invokeBeanFactoryPostProcessors(beanFactory);

		registerBeanPostProcessors(beanFactory);

		initApplicationEventMulticaster();

		registerListeners();

		finishBeanFactoryInitialization(beanFactory);

		active = true;
		finishRefresh();
	}

	@Override
	public void publishEvent(ApplicationEvent event) {
		applicationEventMulticaster.multicastEvent(event);
	}

	protected abstract void refreshBeanFactory() throws BeansException;

	public abstract ConfigurableListableBeanFactory getBeanFactory();

	protected void processConfigurationImports(
		ConfigurableListableBeanFactory beanFactory) {

		if (!(beanFactory instanceof BeanDefinitionRegistry registry)) {
			throw new BeansException("BeanFactory does not support registration");
		}

		ClassLoader classLoader =
			Thread.currentThread().getContextClassLoader();

		if (classLoader == null) {
			classLoader = getClass().getClassLoader();
		}
		ConfigurationClassParser parser = new ConfigurationClassParser(
			new DefaultConditionContext(getEnvironment(), classLoader, registry));
		parser.processConfigurations(beanFactory.getBeanDefinitionsName(), registry);
		parser.finishConfigurationProcessing(registry, classLoader);
	}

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
		applicationEventMulticaster = new SimpleApplicationEventMulticaster(beanFactory);
		beanFactory.addSingleton(APPLICATION_EVENT_MULTICASTER_BEAN_NAME, applicationEventMulticaster);
	}

	//注册监听事件
	protected void registerListeners() {
		for (ApplicationListener listener : getBeansOfType(ApplicationListener.class).values()) {
			applicationEventMulticaster.addApplicationListener(listener);
		}

	}

	protected void finishRefresh() {
		publishEvent(new ContextRefreshedEvent(this));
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
		synchronized (lifecycleMonitor) {
			try {
				doClose();
			} finally {
				if (shutdownHook != null) {
					if (Thread.currentThread() != shutdownHook) {
						try {
							Runtime.getRuntime().removeShutdownHook(shutdownHook);
						} catch (IllegalStateException ignored) {
							// JVM shutdown has begun; the hook will see the closed flag.
						}
					}
					shutdownHook = null;
				}
			}
		}
	}

	@Override
	public void registerShutdownHook() {
		synchronized (lifecycleMonitor) {
			if (closed) {
				throw new IllegalStateException("Cannot register shutdown hook for a closed context");
			}
			if (shutdownHook == null) {
				Thread hook = new Thread(this::close, "TinyCloudShutdownHook");
				Runtime.getRuntime().addShutdownHook(hook);
				shutdownHook = hook;
			}
		}
	}

	protected void doClose() {
		synchronized (lifecycleMonitor) {
			if (closed) {
				return;
			}
			closed = true;
			Throwable failure = null;
			try {
				if (active && applicationEventMulticaster != null) {
					publishEvent(new ContextClosedEvent(this));
				}
			} catch (RuntimeException | Error eventFailure) {
				failure = eventFailure;
			}
			try {
				if (getBeanFactory() != null) {
					destroyBeans();
				}
			} catch (RuntimeException | Error destroyFailure) {
				if (failure == null) {
					failure = destroyFailure;
				} else if (failure != destroyFailure) {
					failure.addSuppressed(destroyFailure);
				}
			} finally {
				active = false;
			}
			if (failure instanceof RuntimeException exception) {
				throw exception;
			}
			if (failure instanceof Error error) {
				throw error;
			}
		}
	}

	protected void destroyBeans() {
		getBeanFactory().destroySingletons();
	}

}
