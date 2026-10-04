package org.springframework.web.method;

import java.lang.reflect.Method;

import org.springframework.beans.BeansException;
import org.springframework.web.annotations.ResponseStatus;

/**
 * @author hch
 * @date 2026/10/4
 */
public class ResponseStatusResolver {

	public Integer resolveStatus(Method method, Class<?> handlerType) {
		ResponseStatus annotation =
			method.getAnnotation(ResponseStatus.class);

		if (annotation == null && handlerType != null) {
			annotation = handlerType.getAnnotation(ResponseStatus.class);
		}

		return annotation == null ? null : annotation.value();
	}

	private void validateAnnotation(
		ResponseStatus annotation,
		String source
	) {
		if (annotation == null) {
			return;
		}

		int status = annotation.value();

		if (status < 200 || status > 599) {
			throw new BeansException(
				"Invalid @ResponseStatus " + status
					+ " on " + source
					+ "; expected 200..599"
			);
		}
	}

	public void validate(Method method, Class<?> handlerType) {
		validateAnnotation(
			method.getAnnotation(ResponseStatus.class),
			method.toGenericString()
		);

		if (handlerType != null) {
			validateAnnotation(
				handlerType.getAnnotation(ResponseStatus.class),
				handlerType.getName()
			);
		}
	}

}