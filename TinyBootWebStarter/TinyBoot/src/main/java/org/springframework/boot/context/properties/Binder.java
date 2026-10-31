package org.springframework.boot.context.properties;

import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.ClassUtils;

import org.springframework.boot.autoconfigure.context.properties.ConfigurationPropertiesBindException;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * @author hch
 * @date 2026/10/23
 */
public class Binder {

	private final ConfigurableEnvironment environment;
	private static final Object MISSING = new Object();
	private static final Pattern TOKEN_PATTERN =
		Pattern.compile("\\[([^\\]]+)\\]|([^.\\[\\]]+)");

	public Binder(Environment environment) {
		Objects.requireNonNull(environment, "environment must not be null");
		if (!(environment instanceof ConfigurableEnvironment configurable)) {
			throw new IllegalArgumentException("Binder requires a ConfigurableEnvironment");
		}
		this.environment = configurable;
	}

	public void bind(String prefix, Object target) {
		Objects.requireNonNull(prefix, "prefix must not be null");
		Objects.requireNonNull(target, "target must not be null");
		List<Source> sources = environment.getPropertySources().getSources().stream()
			.map(Source::new).toList();
		Name root = Name.root(prefix);
		try {
			bindBean(root, target, sources);
		} catch (ConfigurationPropertiesBindException e) {
			throw e;
		} catch (Exception e) {
			throw failure(root, target.getClass(), sources, e);
		}
	}

	private void bindBean(
		Name path,
		Object target,
		List<Source> sources
	) throws Exception {

		for (PropertyDescriptor property :
			Introspector.getBeanInfo(target.getClass(), Object.class).getPropertyDescriptors()) {

			Method setter = property.getWriteMethod();
			if (setter == null) {
				continue;
			}
			Name child = path.property(property.getName());
			if (sources.stream().noneMatch(source -> source.related(child))) {
				continue;
			}
			Type targetType = setter.getGenericParameterTypes()[0];

			try {
				Object existing = null;
				Method getter = property.getReadMethod();

				if (getter != null) {
					getter.trySetAccessible();
					existing = getter.invoke(target);
				}
				Object value = bindValue(
					child, targetType, existing, sources
				);

				if (value != MISSING) {
					setter.trySetAccessible();
					setter.invoke(target, value);
				}

			} catch (ConfigurationPropertiesBindException e) {
				throw e;
			} catch (Exception e) {
				throw failure(child, targetType, sources, e);
			}

		}

	}

	private Object bindValue(
		Name path,
		Type targetType,
		Object existing,
		List<Source> sources
	) {
		try {
			if (sources.stream().noneMatch(source -> source.related(path))) {
				return MISSING;
			}
			Class<?> raw = rawClass(targetType);
			if (raw.isArray()) {
				List<?> values = bindList(path, raw.getComponentType(), sources);
				Object array = Array.newInstance(raw.getComponentType(), values.size());
				for (int i = 0; i < values.size(); i++) {
					Array.set(array, i, values.get(i));
				}
				return array;
			}
			if (List.class.isAssignableFrom(raw)) {
				if (!raw.isAssignableFrom(ArrayList.class)) {
					throw new IllegalArgumentException("Unsupported List type: " + raw.getName());
				}
				return bindList(path, typeArgument(targetType, 0), sources);
			}
			if (Map.class.isAssignableFrom(raw)) {
				if (!raw.isAssignableFrom(LinkedHashMap.class)) {
					throw new IllegalArgumentException("Unsupported Map type: " + raw.getName());
				}
				return bindMap(path, targetType, existing, sources);
			}
			Value value = find(path, sources);
			if (value != null) {
				return convert(value.raw(), raw);
			}
			if (isSimple(raw) || raw == Object.class) {
				throw new IllegalArgumentException("Expected a scalar value or a concrete object type");
			}
			Object bean = existing;
			if (bean == null) {
				Constructor<?> constructor = raw.getDeclaredConstructor();
				constructor.trySetAccessible();
				bean = constructor.newInstance();
			}
			bindBean(path, bean, sources);
			return bean;
		} catch (ConfigurationPropertiesBindException e) {
			throw e;
		} catch (Exception e) {
			throw failure(path, targetType, sources, e);
		}
	}

	private List<Object> bindList(Name path, Type elementType, List<Source> sources) {
		// A higher-priority source replaces the entire list, including nested elements.
		Source owner = sources.stream().filter(source -> source.related(path)).findFirst().orElseThrow();
		List<Source> selected = List.of(owner);
		if (owner.exact(path) != null) {
			throw new IllegalArgumentException("Use indexed properties, for example " + path.display() + "[0]");
		}
		Set<Integer> indexes = new TreeSet<>();
		for (String child : owner.children(path)) {
			if (!child.matches("0|[1-9][0-9]*")) {
				throw new IllegalArgumentException("Invalid list index: " + child);
			}
			indexes.add(Integer.parseInt(child));
		}
		List<Object> result = new ArrayList<>();
		for (int index : indexes) {
			Name child = path.literal(Integer.toString(index));
			if (index != result.size()) {
				throw failure(child, elementType, selected,
					new IllegalArgumentException("List indexes must start at 0 and be contiguous"));
			}
			result.add(bindValue(child, elementType, null, selected));
		}
		return result;
	}

	private Map<String, Object> bindMap(Name path, Type type, Object existing, List<Source> sources) {
		if (typeArgument(type, 0) != String.class) {
			throw new IllegalArgumentException("Only Map<String, T> is supported");
		}
		Type valueType = typeArgument(type, 1);
		Set<String> keys = new LinkedHashSet<>();
		for (Source source : sources) {
			if (source.related(path)) {
				if (source.exact(path) != null) {
					throw new IllegalArgumentException("Use child properties to configure a Map");
				}
				keys.addAll(source.children(path));
			}
		}
		Map<String, Object> result = new LinkedHashMap<>();
		if (existing instanceof Map<?, ?> defaults) {
			for (Map.Entry<?, ?> entry : defaults.entrySet()) {
				if (!(entry.getKey() instanceof String key)) {
					throw new IllegalArgumentException("Existing Map contains a non-String key");
				}
				result.put(key, entry.getValue());
			}
		}
		for (String key : keys) {
			Name child = path.literal(key);
			result.put(key, bindValue(child, valueType, result.get(key), sources));
		}
		return result;
	}

	private Value find(Name path, List<Source> sources) {
		for (Source source : sources) {
			Value value = source.exact(path);
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	private Object convert(Object value, Class<?> targetType) {
		Class<?> boxed = ClassUtils.primitiveToWrapper(targetType);
		Object resolved = value instanceof String text ? environment.resolvePlaceholders(text) : value;
		if (boxed.isInstance(resolved)) {
			return resolved;
		}
		var conversionService = environment.getConversionService();
		if (!conversionService.canConvert(resolved.getClass(), boxed)) {
			throw new IllegalArgumentException("No converter from " + resolved.getClass().getName()
				+ " to " + boxed.getName());
		}
		Object result = conversionService.convert(resolved, boxed);
		if (result == null) {
			throw new IllegalArgumentException("Configured value converted to null");
		}
		return result;
	}

	private boolean isSimple(Class<?> type) {
		Class<?> boxed = ClassUtils.primitiveToWrapper(type);
		return boxed == String.class || boxed == Boolean.class || boxed == Character.class
			|| Number.class.isAssignableFrom(boxed) || boxed.isEnum()
			|| environment.getConversionService().canConvert(String.class, boxed);
	}

	private Class<?> rawClass(Type type) {
		if (type instanceof Class<?> raw) {
			return raw;
		}
		if (type instanceof ParameterizedType parameterized
			&& parameterized.getRawType() instanceof Class<?> raw) {
			return raw;
		}
		throw new IllegalArgumentException("Cannot resolve target type: " + type.getTypeName());
	}

	private Type typeArgument(Type type, int index) {
		if (!(type instanceof ParameterizedType parameterized)) {
			throw new IllegalArgumentException("Explicit generic arguments are required: " + type.getTypeName());
		}
		return parameterized.getActualTypeArguments()[index];
	}

	private ConfigurationPropertiesBindException failure(
		Name path, Type type, List<Source> sources, Throwable cause) {
		if (cause instanceof InvocationTargetException invocation && invocation.getCause() != null) {
			cause = invocation.getCause();
		}
		String origin = sources.stream().filter(source -> source.related(path))
			.map(source -> source.propertySource.getName()).findFirst().orElse("<unknown>");
		return new ConfigurationPropertiesBindException(
			"Failed to bind property '" + path.display() + "' to " + type.getTypeName()
				+ " from " + origin + ": " + cause.getMessage(), cause);
	}

	private static String environmentName(Name path) {
		return path.display().replace('.', '_').replace('-', '_').toUpperCase(Locale.ROOT);
	}

	private static String relaxed(String value) {
		return value.replace("-", "")
			.replace("_", "")
			.toLowerCase(Locale.ROOT);
	}

	private static String kebab(String value) {
		return value
			.replaceAll("([A-Z]+)([A-Z][a-z])", "$1-$2")
			.replaceAll("([a-z0-9])([A-Z])", "$1-$2")
			.toLowerCase(Locale.ROOT);
	}

	private static List<String> tokens(String name) {
		List<String> result = new ArrayList<>();
		Matcher matcher = TOKEN_PATTERN.matcher(name);

		while (matcher.find()) {
			result.add(
				matcher.group(1) != null
					? matcher.group(1)
					: matcher.group(2)
			);
		}

		return result;
	}

	private record Segment(String text, boolean literal) {
	}

	private record Name(
		List<Segment> segments
	) {
		static Name root(String prefix) {
			return new Name(tokens(prefix).stream()
				.map(token -> new Segment(token, false))
				.toList());
		}

		Name property(String name) {
			return append(new Segment(name, false));
		}

		Name literal(String name) {
			return append(new Segment(name, true));
		}

		private Name append(Segment segment) {
			List<Segment> result = new ArrayList<>(segments);
			result.add(segment);
			return new Name(List.copyOf(result));
		}

		boolean matchesPrefix(List<String> actual) {
			if (actual.size() < segments.size()) {
				return false;
			}
			for (int i = 0; i < segments.size(); i++) {
				Segment expected = segments.get(i);
				String candidate = actual.get(i);

				boolean matches = expected.literal()
					? expected.text().equals(candidate)
					: relaxed(expected.text()).equals(relaxed(candidate));

				if (!matches) {
					return false;
				}
			}
			return true;
		}

		String display() {
			StringBuilder result = new StringBuilder();
			for (Segment segment : segments) {
				if (segment.literal()) {
					result.append('[').append(segment.text()).append(']');
				} else {
					if (!result.isEmpty()) {
						result.append('.');
					}
					result.append(kebab(segment.text()));
				}
			}
			return result.toString();
		}
	}

	private record Entry(String name, List<String> tokens) {
	}

	private record Value(Object raw) {
	}

	private static final class Source {
		private final PropertySource<?> propertySource;
		private final List<Entry> entries;

		Source(PropertySource<?> propertySource) {
			this.propertySource = propertySource;

			if (!(propertySource instanceof EnumerablePropertySource<?> enumerable)) {
				throw new IllegalArgumentException(
					"Binding requires enumerable property sources: "
						+ propertySource.getName()
				);
			}
			this.entries = Arrays.stream(enumerable.getPropertyNames())
				.map(name -> new Entry(name, tokens(name)))
				.toList();
		}
		private boolean systemEnvironment() {
			return propertySource instanceof SystemEnvironmentPropertySource;
		}

		Value exact(Name path) {
			if (systemEnvironment()) {
				Object value = propertySource.getProperty(path.display());
				return value == null ? null : new Value(value);
			}

			Value found = null;
			for (Entry entry : entries) {
				if (entry.tokens().size() != path.segments().size() || !path.matchesPrefix(entry.tokens())) {
					continue;
				}
				Object raw = propertySource.getProperty(entry.name());
				if (raw == null) {
					continue;
				}
				if (found != null) {
					throw new IllegalArgumentException(
						"Multiple equivalent property names for "
							+ path.display()
					);
				}
				found = new Value(raw);
			}
			return found;
		}

		boolean related(Name path) {
			if (systemEnvironment()) {
				return propertySource.getProperty(path.display()) != null
					|| hasDescendants(path);
			}
			return entries.stream().anyMatch(
				entry -> path.matchesPrefix(entry.tokens())
			);
		}

		boolean hasDescendants(Name path) {
			if (systemEnvironment()) {
				String prefix = environmentName(path) + "_";

				return entries.stream().anyMatch(
					entry -> entry.name().startsWith(prefix)
				);
			}
			return entries.stream().anyMatch(entry ->
				entry.tokens().size() > path.segments().size()
					&& path.matchesPrefix(entry.tokens())
			);
		}

		Set<String> children(Name path) {
			if (systemEnvironment()) {
				throw new IllegalArgumentException(
					"Collection discovery from environment variables"
						+ " is not supported"
				);
			}
			Set<String> children = new LinkedHashSet<>();

			int childIndex = path.segments().size();
			for (Entry entry : entries) {
				if (entry.tokens().size() > childIndex
					&& path.matchesPrefix(entry.tokens())) {

					children.add(entry.tokens().get(childIndex));
				}
			}
			return children;
		}
	}

}
