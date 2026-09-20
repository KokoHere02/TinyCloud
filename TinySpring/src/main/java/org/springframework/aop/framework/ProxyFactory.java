package org.springframework.aop.framework;

import org.springframework.aop.AdvisedSupport;

/**
 * @author hch
 * @date 2026/9/20
 */
public class ProxyFactory {

	private final AdvisedSupport advisedSupport;

	public ProxyFactory(AdvisedSupport advisedSupport) {
		this.advisedSupport = advisedSupport;
	}

	public Object getProxy() {
		return createProxy().getProxy();
	}

	private AopProxy createProxy() {
		if (advisedSupport.isProxyTargetClass()) {
			return new CglibAopProxy(advisedSupport);
		}
		return new JdkDynamicAopProxy(advisedSupport);
	}

}