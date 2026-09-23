package org.springframework.aop.framework;

import java.lang.reflect.Method;
import java.util.List;

import net.sf.cglib.proxy.Enhancer;
import net.sf.cglib.proxy.MethodInterceptor;
import net.sf.cglib.proxy.MethodProxy;

import org.springframework.aop.AdvisedSupport;

/**
 * @author hch
 * @date 2026/9/19
 */
public class CglibAopProxy implements AopProxy{

	private final AdvisedSupport advised;

	public CglibAopProxy(AdvisedSupport advised) {
		this.advised = advised;
	}

	@Override
	public Object getProxy() {
		Enhancer enhancer = new Enhancer();
		enhancer.setSuperclass(advised.getTargetSource().getTarget().getClass());
		enhancer.setInterfaces(advised.getTargetSource().getTargetClass());
		enhancer.setCallback(new DynamicAdvisedInterceptor(advised));
		return enhancer.create();
	}

	private static class DynamicAdvisedInterceptor implements MethodInterceptor {

		private final AdvisedSupport advised;

		public DynamicAdvisedInterceptor(AdvisedSupport advised) {
			this.advised = advised;
		}

		@Override
		public Object intercept(Object proxy, Method method, Object[] objects, MethodProxy methodProxy) throws Throwable {
			Object target = advised.getTargetSource().getTarget();
			Class<?> targetClass = target.getClass();
			Object retVal = null;
			List<Object> chain = this.advised.getInterceptorsAndDynamicInterceptionAdvice(method, targetClass);
			CglibMethodInvocation methodInvocation =
				new CglibMethodInvocation(proxy, target, method, objects, targetClass, chain, methodProxy);
			if (chain == null || chain.isEmpty()) {
				retVal = methodProxy.invoke(target, objects);
			} else {
				retVal = methodInvocation.proceed();
			}
			return retVal;
		}
	}

	private static class CglibMethodInvocation extends ReflectiveMethodInvocation {

		private final MethodProxy methodProxy;

		public CglibMethodInvocation(Object proxy, Object target, Method method,
		                             Object[] arguments, Class<?> targetClass,
		                             List<Object> interceptorsAndDynamicMethodMatchers, MethodProxy methodProxy)  {
			super(target, method, arguments, proxy, targetClass, interceptorsAndDynamicMethodMatchers);
			this.methodProxy = methodProxy;
		}

		@Override
		public Object proceed() throws Throwable {
			return super.proceed();
		}

	}


}