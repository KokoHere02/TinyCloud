package org.batis.plugin;

import java.util.ArrayList;
import java.util.List;

import org.batis.executor.Executor;

/**
 * @author hch
 * @date 2026/10/1
 */
public class InterceptorChain {

	private final List<Interceptor> interceptors = new ArrayList<>();

	public void addInterceptor(Interceptor interceptor) {
		interceptors.add(interceptor);
	}

	public Executor pluginAll(Executor target) {
		for (Interceptor interceptor : interceptors) {
			target = Plugin.wrap(target, interceptor);
		}
		return target;
	}
}