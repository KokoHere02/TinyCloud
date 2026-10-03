package org.springframework.web.http;

import java.lang.reflect.Type;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/3
 */
public interface HttpMessageConverter {

	boolean canRead(Type targetType, String contentType);

	Object read(
		Type targetType,
		HttpServletRequest request
	) throws Exception;

	boolean canWrite(Class<?> valueType, String contentType);

	void write(
		Object value,
		HttpServletResponse response
	) throws Exception;

}
