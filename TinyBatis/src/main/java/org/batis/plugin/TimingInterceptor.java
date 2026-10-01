package org.batis.plugin;

/**
 * @author hch
 * @date 2026/10/1
 */
public class TimingInterceptor implements Interceptor{

	@Override
	public Object intercept(Invocation invocation) throws Throwable {
		long start = System.nanoTime();
		try {
			return invocation.proceed();

		} finally {
			long end = System.nanoTime();
			System.out.println(
				invocation.method().getName()
						+ " took " + (end - start) + " ns"
			);
		}
	}

}
