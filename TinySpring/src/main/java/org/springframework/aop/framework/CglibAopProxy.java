package org.springframework.aop.framework;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import net.sf.cglib.proxy.Callback;
import net.sf.cglib.proxy.Enhancer;
import net.sf.cglib.proxy.Factory;
import net.sf.cglib.proxy.MethodInterceptor;
import net.sf.cglib.proxy.MethodProxy;
import org.objenesis.Objenesis;
import org.objenesis.ObjenesisStd;

import org.springframework.aop.AdvisedSupport;

/**
 * @author hch
 * @date 2026/9/19
 */
public class CglibAopProxy implements AopProxy{

	private final AdvisedSupport advised;
	private static final Objenesis OBJENESIS = new ObjenesisStd();

	public CglibAopProxy(AdvisedSupport advised) {
		this.advised = advised;
	}

	@Override
	public Object getProxy() {
		Enhancer enhancer = new Enhancer();
		Class<?> targetClass = advised.getTargetSource().getTarget().getClass();
		if (Modifier.isFinal(targetClass.getModifiers())) {
			throw new IllegalStateException(
				"Cannot create class proxy for final class: "
					+ targetClass.getName()
			);
		}
		enhancer.setClassLoader(targetClass.getClassLoader());
		enhancer.setSuperclass(targetClass);
		enhancer.setInterfaces(advised.getTargetSource().getTargetClass());
		enhancer.setUseFactory(true);
		enhancer.setCallbackType(MethodInterceptor.class);
		Class<?> proxyClass = enhancer.createClass();
		Object proxy = OBJENESIS.newInstance(proxyClass);
		Factory factory = (Factory) proxy;

		factory.setCallbacks(new Callback[] {
			new DynamicAdvisedInterceptor(advised)
		});

		return proxy;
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