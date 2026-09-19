package org.springframework.aop;

/**
 * @author hch
 * @date 2026/9/19
 */
public class TargetSource {

	private final Object target;

	public TargetSource(Object target) {
		this.target = target;
	}

	public Class<?>[] getTargetClass() {
		return target.getClass().getInterfaces();
	}

	public Object getTarget() {
		return target;
	}

}