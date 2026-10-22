package org.springframework.boot.autoconfigure.web.servlet;

import org.springframework.beans.BeansException;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * @author hch
 * @date 2026/10/22
 */
@AutoConfiguration
@ConditionalOnProperty(
	name = "spring.main.web-application-type",
	havingValue = "servlet",
	matchIfMissing = true
)
@ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
public class DispatcherServletAutoConfiguration implements ApplicationContextAware {

	private ConfigurableApplicationContext context;

	@Bean
	@ConditionalOnMissingBean
	public DispatcherServlet dispatcherServlet() {
		return new DispatcherServlet(context);
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		this.context = (ConfigurableApplicationContext) applicationContext;
	}

}