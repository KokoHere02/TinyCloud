package org.batis.plugin;

/**
 * @author hch
 * @date 2026/10/1
 */
public interface Interceptor {
	Object intercept(Invocation invocation) throws Throwable;
}
