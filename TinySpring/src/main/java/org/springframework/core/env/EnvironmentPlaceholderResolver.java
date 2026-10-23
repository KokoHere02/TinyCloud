package org.springframework.core.env;

import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.BeansException;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/10/22
 */
public class EnvironmentPlaceholderResolver implements StringValueResolver {

	private static final Pattern PLACEHOLDER =
		Pattern.compile("\\$\\{([^{}]*)\\}");

	private final Function<String, String> propertyLookup;

	public EnvironmentPlaceholderResolver(Environment environment) {
		this(Objects.requireNonNull(environment)::getProperty);
	}

	public EnvironmentPlaceholderResolver(
		Function<String, String> propertyLookup) {

		this.propertyLookup = Objects.requireNonNull(propertyLookup);
	}

	@Override
	public String resolveStringValue(String text) {
		if (text == null) {
			return null;
		}
		Matcher matcher = PLACEHOLDER.matcher(text);
		StringBuffer result = new StringBuffer();
		while (matcher.find()) {
			String expression = matcher.group(1);
			int separator = expression.indexOf(":");
			String key = separator < 0
				? expression
				: expression.substring(0, separator);

			String defaultValue = separator < 0
				? null
				: expression.substring(separator + 1);

			if (key.isBlank()) {
				throw new BeansException("Placeholder key must not be blank");
			}

			String value = propertyLookup.apply(key);
			if (value == null) {
				value = defaultValue;
			}

			if (value == null) {
				throw new BeansException(
					"Could not resolve placeholder: " + key);
			}
			matcher.appendReplacement(
				result, Matcher.quoteReplacement(value));
		}
		matcher.appendTail(result);
		String resolved = result.toString();
		if (resolved.contains("${")) {
			throw new BeansException(
				"Nested, recursive or malformed placeholders are not supported");
		}
		return resolved;
	}

}