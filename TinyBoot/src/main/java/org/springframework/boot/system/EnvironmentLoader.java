package org.springframework.boot.system;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * @author hch
 * @date 2026/10/20
 */
public class EnvironmentLoader {

	private static final String ACTIVE_PROFILES =
		"spring.profiles.active";

	private static final String ADDITIONAL_LOCATION =
		"spring.config.additional-location";

	public static StandardEnvironment load(
		String[] args,
		Map<String, Object> defaults) {
		return load(args, defaults, new DefaultConversionService());
	}

	public static StandardEnvironment load(
		String[] args,
		Map<String, Object> defaults,
		ConversionService conversionService) {

		Map<String, Object> defaultProperties = defaults == null ? Map.of() : defaults;
		List<PropertySource<?>> startupSources = createStartupSources(args);
		StandardEnvironment bootstrap = createEnvironment(conversionService, startupSources, List.of(), defaultProperties);
		List<ConfigLocation> locations = resolveLocations(
			bootstrap.getProperty(ADDITIONAL_LOCATION)
		);
		ClassLoader classLoader =
			Thread.currentThread().getContextClassLoader();
		if (classLoader == null) {
			classLoader = EnvironmentLoader.class.getClassLoader();
		}
		List<MapPropertySource> baseSources = new ArrayList<>();

		for (ConfigLocation location : locations) {
			baseSources.add(loadProperties(
				location,
				"application.properties",
				classLoader
			));
		}

		List<PropertySource<?>> baseSourcesByPriority =
			new ArrayList<>();

		for (int i = baseSources.size() - 1; i >= 0; i--) {
			addIfPresent(baseSourcesByPriority, baseSources.get(i));
		}
		StandardEnvironment profileEnvironment = createEnvironment(
			conversionService,
			startupSources,
			baseSourcesByPriority,
			defaultProperties
		);

		List<String> profiles = parseProfiles(
			profileEnvironment.getProperty(ACTIVE_PROFILES)
		);
		List<PropertySource<?>> configSources = new ArrayList<>();
		for (int i = locations.size() - 1; i >= 0; i--) {
			ConfigLocation location = locations.get(i);

			for (int j = profiles.size() - 1; j >= 0; j--) {
				String filename = "application-" + profiles.get(j) + ".properties";
				MapPropertySource source = loadProperties(location, filename, classLoader);
				if (source != null) {
					if (source.getProperty(ACTIVE_PROFILES) != null) {
						throw new IllegalStateException(
							ACTIVE_PROFILES
								+ " must not be declared in "
								+ source.getName()
						);
					}
					configSources.add(source);
				}
			}
			addIfPresent(configSources, baseSources.get(i));
		}
		return createEnvironment(
			conversionService,
			startupSources,
			configSources,
			defaultProperties
		);
	}
	private static List<PropertySource<?>> createStartupSources(String[] args) {
		List<PropertySource<?>> sources = new ArrayList<>();
		sources.add(new MapPropertySource(
			"commandLineArgs",
			parseCommandLineArgs(args)
		));
		Map<String, Object> systemProperties = new HashMap<>();

		System.getProperties().forEach((key, value) ->
			systemProperties.put(key.toString(), value)
		);
		sources.add(new MapPropertySource(
			"systemProperties",
			systemProperties
		));
		sources.add(new SystemEnvironmentPropertySource(
			"systemEnvironment",
			System.getenv()
		));
		return sources;
	}

	private static StandardEnvironment createEnvironment(
		ConversionService conversionService,
		List<PropertySource<?>> startupSources,
		List<PropertySource<?>> configSources,
		Map<String, Object> defaults
	) {
		StandardEnvironment environment =
			new StandardEnvironment(conversionService);
		for (PropertySource<?> source : startupSources) {
			environment.getPropertySources().addLast(source);
		}
		for (PropertySource<?> source : configSources) {
			environment.getPropertySources().addLast(source);
		}
		environment.getPropertySources().addLast(
			new MapPropertySource("defaultProperties", defaults)
		);
		return environment;
	}

	private static List<ConfigLocation> resolveLocations(String additionalLocations) {
		List<ConfigLocation> locations = new ArrayList<>();
		locations.add(new ConfigLocation("classpath:/", null));
		locations.add(fileLocation("./config/", false));
		if (additionalLocations == null
			|| additionalLocations.isBlank()) {
			return locations;
		}
		for (String item : additionalLocations.split(",", -1)) {
			String location = item.trim();
			if (location.isEmpty()) {
				throw new IllegalArgumentException(
					"Empty location in " + ADDITIONAL_LOCATION
				);
			}
			ConfigLocation candidate = fileLocation(location, true);
			locations.removeIf(existing ->
				candidate.directory().equals(existing.directory())
			);
			locations.add(candidate);
		}
		return locations;
	}

	private static ConfigLocation fileLocation(
		String location,
		boolean required
	) {
		Path directory = toPath(location).toAbsolutePath().normalize();
		if (!Files.isDirectory(directory)) {
			if (required || Files.exists(directory)) {
				throw new IllegalArgumentException(
					"Configuration directory does not exist"
						+ " or is not a directory: " + directory
				);
			}
		}
		return new ConfigLocation(
			directory.toUri().toString(),
			directory
		);
	}

	private static Path toPath(String location) {
		if (!location.startsWith("file:")) {
			return Path.of(location);
		}
		String path = location.substring("file:".length());
		if (path.startsWith("/")) {
			return Path.of(URI.create(location));
		}
		return Path.of(path);
	}

	private static List<String> parseProfiles(String value) {
		if (value == null || value.isBlank()) {
			return List.of();
		}
		Set<String> profiles = new LinkedHashSet<>();

		for (String item : value.split(",", -1)) {
			String profile = item.trim();

			if (!profile.matches("[A-Za-z0-9_-]+")) {
				throw new IllegalArgumentException(
					"Invalid active profile: '" + profile + "'"
				);
			}

			profiles.add(profile);
		}
		return new ArrayList<>(profiles);
	}

	private static MapPropertySource loadProperties(
		ConfigLocation location,
		String filename,
		ClassLoader classLoader) {
		String resourceName = location.directory() == null
			? location.name() + filename
			: location.directory().resolve(filename).toUri().toString();
		try (InputStream input = openStream(
			location, filename, classLoader)) {
			if (input == null) {
				return null;
			}
			Properties properties = new Properties();
			properties.load(new InputStreamReader(
				input,
				StandardCharsets.UTF_8
			));
			Map<String, Object> values = new LinkedHashMap<>();
			properties.forEach((key, value) ->
				values.put(key.toString(), value)
			);
			if (values.containsKey(ADDITIONAL_LOCATION)) {
				throw new IllegalStateException(
					ADDITIONAL_LOCATION
						+ " must be supplied through startup properties,"
						+ " not " + resourceName
				);
			}
			return new MapPropertySource(
				"applicationConfig[" + resourceName + "]",
				values
			);
		} catch (IOException | IllegalArgumentException e){
			throw new IllegalStateException(
				"Failed to load configuration: " + resourceName,
				e
			);
		}
	}
	private static InputStream openStream(
		ConfigLocation location,
		String filename,
		ClassLoader classLoader
	) throws IOException {
		if (location.directory() == null) {
			return classLoader.getResourceAsStream(filename);
		}
		Path file = location.directory().resolve(filename);
		try {
			return Files.newInputStream(file);
		} catch (NoSuchFileException e) {
			// 目录中不要求每一种配置文件都存在。
			return null;
		}
	}

	private static void addIfPresent(
		List<PropertySource<?>> sources,
		PropertySource<?> source) {

		if (source != null) {
			sources.add(source);
		}
	}

	private static Map<String, Object> parseCommandLineArgs(
		String[] args) {
		Map<String, Object> properties = new LinkedHashMap<>();
		for (String arg : args) {
			if (!arg.startsWith("--")) {
				continue;
			}

			int separator = arg.indexOf('=');

			if (separator <= 2) {
				throw new IllegalArgumentException(
					"Invalid command line argument: " + arg);
			}
			String key = arg.substring(2, separator);
			String value = arg.substring(separator + 1);

			properties.put(key, value);
		}
		return properties;
	}

	private static Map<String, Object> loadApplicationProperties() {
		Properties properties = new Properties();

		ClassLoader classLoader =
			Thread.currentThread().getContextClassLoader();
		if (classLoader == null) {
			classLoader = EnvironmentLoader.class.getClassLoader();
		}
		try (InputStream input = classLoader.getResourceAsStream(
			"application.properties")) {
			if (input == null) {
				return Map.of();
			}

			// 支持 UTF-8 编码
			properties.load(new InputStreamReader(
				input, StandardCharsets.UTF_8));

		} catch (IOException e) {
			throw new IllegalStateException(
				"Failed to load application.properties", e);
		}
		Map<String, Object> result = new HashMap<>();

		properties.forEach((key, value) ->
			result.put(key.toString(), value));
		return result;
	}

	private record ConfigLocation(String name, Path directory) {
	}

}
