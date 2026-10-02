package org.springframework.web.servlet.handler;

import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.HandlerExecutionChain;

/**
 * @author hch
 * @date 2026/10/2
 */
public class BeanNameUrlHandlerMapping implements HandlerMapping, ApplicationContextAware, InitializingBean {

	private ApplicationContext applicationContext;
	private final Map<String, String> handlerMap = new HashMap<>();


	@Override
	public HandlerExecutionChain getHandler(HttpServletRequest request) throws Exception {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		String beanName = handlerMap.get(path);
		if (beanName == null) {
			return null;
		}
		Object handler = applicationContext.getBean(beanName);
		return new HandlerExecutionChain(handler);
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		for (String beanName : applicationContext.getBeanDefinitionsName()) {
			if (beanName.startsWith("/")) {
				handlerMap.put(beanName, beanName);
			}
		}
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		this.applicationContext = applicationContext;
	}

}