package org.springframework.aop.framework;

import java.lang.reflect.Method;
import java.util.List;

import org.springframework.aop.AdvisedSupport;

/**
 * @author hch
 * @date 2026/9/23
 */
public interface AdvisorChainFactory {

	List<Object> getInterceptorsAndDynamicInterceptionAdvice(AdvisedSupport config, Method method, Class<?> targetClass);

}
