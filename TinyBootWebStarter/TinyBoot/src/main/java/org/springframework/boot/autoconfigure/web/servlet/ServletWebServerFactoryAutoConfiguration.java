package org.springframework.boot.autoconfigure.web.servlet;

import org.apache.catalina.startup.Tomcat;

import org.springframework.beans.BeansException;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.server.ServletWebServerFactory;
import org.springframework.boot.web.server.tomcat.TomcatServletWebServerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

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
@ConditionalOnClass(name = {
	"jakarta.servlet.Servlet",
	"org.apache.catalina.startup.Tomcat"
})
public class ServletWebServerFactoryAutoConfiguration implements ApplicationContextAware {

	private Environment environment;

	@Bean
	@ConditionalOnMissingBean(ServletWebServerFactory.class)
	public ServletWebServerFactory servletWebServerFactory() {
		return new TomcatServletWebServerFactory(environment);
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		this.environment = applicationContext.getEnvironment();
	}

}