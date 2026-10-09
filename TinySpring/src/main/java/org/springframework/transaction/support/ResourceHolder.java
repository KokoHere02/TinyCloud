package org.springframework.transaction.support;

/**
 * @author hch
 * @date 2026/10/9
 */
public interface ResourceHolder {

	void reset();

	void unbound();

	boolean isVoid();
}
