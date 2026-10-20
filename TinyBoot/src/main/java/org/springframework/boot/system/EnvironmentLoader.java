package org.springframework.boot.system;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * @author hch
 * @date 2026/10/20
 */
public class EnvironmentLoader {

	public static StandardEnvironment load(
		String[] args,
		Map<String, Object> defaults) {
		return load(args, defaults, new DefaultConversionService());
	}

	public static StandardEnvironment load(
		String[] args,
		Map<String, Object> defaults,
		ConversionService conversionService) {
		StandardEnvironment environment = new StandardEnvironment(conversionService);
		MutablePropertySources sources =
			environment.getPropertySources();
		// 1. 命令行参数（最高优先级）
		sources.addLast(new MapPropertySource(
			"commandLineArgs",
			parseCommandLineArgs(args)
		));

		// 2. JVM 系统属性
		Map<String, Object> systemProperties = new HashMap<>();
		System.getProperties().forEach((key, value) ->
			systemProperties.put(key.toString(), value));

		sources.addLast(new MapPropertySource(
			"systemProperties",
			systemProperties
		));
		// 3. 操作系统环境变量
		sources.addLast(new SystemEnvironmentPropertySource(
			"systemEnvironment",
			System.getenv()
		));

		// 4. application.properties
		sources.addLast(new MapPropertySource(
			"applicationProperties",
			loadApplicationProperties()
		));

		// 5. 默认配置（最低优先级）
		sources.addLast(new MapPropertySource(
			"defaultProperties",
			defaults == null ? Map.of() : defaults
		));
		return environment;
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

}
