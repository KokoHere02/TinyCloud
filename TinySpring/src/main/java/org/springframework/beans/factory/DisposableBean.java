package org.springframework.beans.factory;

/**
 * @author hch
 * @date 2026/9/14
 */
public interface DisposableBean {

	void destroy() throws Exception;
}
