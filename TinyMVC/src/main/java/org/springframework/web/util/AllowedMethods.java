package org.springframework.web.util;

import java.util.Collection;
import java.util.EnumSet;
import java.util.stream.Collectors;

import org.springframework.web.enums.RequestMethod;

/**
 * @author hch
 * @date 2026/10/5
 */
public final class AllowedMethods {

	private AllowedMethods() {
	}

	public static EnumSet<RequestMethod> complete(
		Collection<RequestMethod> declaredMethods) {
		EnumSet<RequestMethod> result =
			EnumSet.noneOf(RequestMethod.class);
		result.addAll(declaredMethods);
		if (result.isEmpty()) {
			return result;
		}

		if (result.contains(RequestMethod.GET)) {
			result.add(RequestMethod.HEAD);
		}
		result.add(RequestMethod.OPTIONS);

		return result;
	}

	public static String format(
		Collection<RequestMethod> methods) {
		EnumSet<RequestMethod> ordered =
			EnumSet.noneOf(RequestMethod.class);

		ordered.addAll(methods);

		return ordered.stream()
			.map(Enum::name)
			.collect(Collectors.joining(", "));
	}
}