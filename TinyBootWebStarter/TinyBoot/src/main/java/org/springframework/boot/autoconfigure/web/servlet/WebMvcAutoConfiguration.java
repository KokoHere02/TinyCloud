package org.springframework.boot.autoconfigure.web.servlet;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.web.method.DefaultHandlerExceptionResolver;
import org.springframework.web.method.ExceptionHandlerExceptionResolver;
import org.springframework.web.servlet.mvc.OptionsHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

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
	"org.springframework.web.servlet.DispatcherServlet"
})
public class WebMvcAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean(RequestMappingHandlerMapping.class)
	public RequestMappingHandlerMapping requestMappingHandlerMapping() {
		return new RequestMappingHandlerMapping();
	}

	@Bean
	@ConditionalOnMissingBean(RequestMappingHandlerAdapter.class)
	public RequestMappingHandlerAdapter requestMappingHandlerAdapter() {
		return new RequestMappingHandlerAdapter();
	}

	@Bean
	@ConditionalOnMissingBean(OptionsHandlerAdapter.class)
	public OptionsHandlerAdapter optionsHandlerAdapter() {
		return new OptionsHandlerAdapter();
	}

	@Bean
	@ConditionalOnMissingBean(ExceptionHandlerExceptionResolver.class)
	public ExceptionHandlerExceptionResolver exceptionHandlerExceptionResolver() {
		return new ExceptionHandlerExceptionResolver();
	}

	@Bean
	@ConditionalOnMissingBean(DefaultHandlerExceptionResolver.class)
	public DefaultHandlerExceptionResolver defaultHandlerExceptionResolver() {
		return new DefaultHandlerExceptionResolver();
	}

}