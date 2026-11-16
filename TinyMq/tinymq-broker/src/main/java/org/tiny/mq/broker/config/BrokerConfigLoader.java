package org.tiny.mq.broker.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

/**
 * @author hch
 * @date 2026/11/16
 */
public final class BrokerConfigLoader {

	private static final Path DEFAULT_CONFIG = Path.of("broker.properties");

	private static final Set<String> SUPPORTED_KEYS = Set.of(
		"broker.name",
		"broker.listen.port",
		"broker.advertised.address",
		"broker.data.dir",
		"nameserver.host",
		"nameserver.port",
		"nameserver.request.timeout.ms",
		"nameserver.heartbeat.interval.ms",
		"nameserver.retry.interval.ms"
	);

	private BrokerConfigLoader() {
	}

	public static BrokerConfig load(String[] args) throws IOException {
		Path explicitPath = parseConfigPath(args);

		Path configPath = explicitPath == null
			? DEFAULT_CONFIG
			: explicitPath;

		BrokerConfig config = new BrokerConfig();

		if (explicitPath != null || Files.exists(configPath)) {
			Properties properties = readProperties(configPath);
			applyProperties(config, properties);
		}

		validate(config);
		return config;

	}

	private static void validate(BrokerConfig config) {
		requireText("broker.name", config.getBrokerName());
		requireText("broker.advertised.address", config.getAdvertisedAddress());
		requireText("nameserver.host", config.getNameServerHost());

		requirePort("broker.listen.port", config.getListenPort());
		requirePort("nameserver.port", config.getNameServerPort());

		requirePositive(
			"nameserver.request.timeout.ms",
			config.getRequestTimeoutMillis()
		);

		requireNanosConvertible(
			"nameserver.heartbeat.interval.ms",
			config.getHeartbeatIntervalMillis()
		);

		requireNanosConvertible(
			"nameserver.retry.interval.ms",
			config.getRetryIntervalMillis()
		);

		if (config.getDataDir() == null) {
			throw new IllegalArgumentException("broker.data.dir 不能为空");
		}

	}
	private static void requireText(String key, String value) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(key + " 不能为空");
		}
	}

	private static void requirePort(String key, int port) {
		if (port < 1 || port > 65535) {
			throw new IllegalArgumentException(
				key + " 必须在 1～65535 之间：" + port
			);
		}
	}

	private static void requirePositive(String key, long value) {
		if (value <= 0) {
			throw new IllegalArgumentException(
				key + " 必须大于 0：" + value
			);
		}
	}

	private static void requireNanosConvertible(String key, long millis) {
		requirePositive(key, millis);

		if (millis > Long.MAX_VALUE / 1_000_000) {
			throw new IllegalArgumentException(key + " 过大，无法转换为纳秒");
		}
	}

	private static void applyProperties(BrokerConfig config, Properties properties) {
		setIfPresent(properties, "broker.name",
			config::setBrokerName);

		setIfPresent(properties, "broker.listen.port",
			value -> config.setListenPort(parseInt("broker.listen.port", value)));

		setIfPresent(properties, "broker.advertised.address",
			config::setAdvertisedAddress);

		setIfPresent(properties, "broker.data.dir",
			value -> config.setDataDir(Path.of(value)));

		setIfPresent(properties, "nameserver.host",
			config::setNameServerHost);

		setIfPresent(properties, "nameserver.port",
			value -> config.setNameServerPort(parseInt("nameserver.port", value)));

		setIfPresent(properties, "nameserver.request.timeout.ms",
			value -> config.setRequestTimeoutMillis(
				parseLong("nameserver.request.timeout.ms", value)));

		setIfPresent(properties, "nameserver.heartbeat.interval.ms",
			value -> config.setHeartbeatIntervalMillis(
				parseLong("nameserver.heartbeat.interval.ms", value)));

		setIfPresent(properties, "nameserver.retry.interval.ms",
			value -> config.setRetryIntervalMillis(
				parseLong("nameserver.retry.interval.ms", value)));
	}

	private static void setIfPresent(
		Properties properties,
		String key,
		Consumer<String> setter
	) {
		String value = properties.getProperty(key);

		if (value == null) {
			return;
		}
		value = value.trim();
		if (value.isEmpty()) {
			throw new IllegalArgumentException(key + " 不能为空");
		}

		setter.accept(value);
	}

	private static int parseInt(String key, String value) {
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException(key + " 必须是整数：" + value, e);
		}
	}

	private static long parseLong(String key, String value) {
		try {
			return Long.parseLong(value);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException(key + " 必须是整数：" + value, e);
		}
	}


	private static Properties readProperties(Path path) throws IOException {
		Properties properties = new Properties();
		try(Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IOException e) {
			throw new IOException("读取 Broker 配置失败：" + path.toAbsolutePath(), e);
		}
		for (String key : properties.stringPropertyNames()) {
			if (!SUPPORTED_KEYS.contains(key)) {
				throw new IllegalArgumentException("未知配置项：" + key);
			}
		}
		return properties;
	}

	private static Path parseConfigPath(String[] args) {
		Path configPath = null;

		for (String arg : args) {
			if (!arg.startsWith("--config=")) {
				throw new IllegalArgumentException("未知启动参数：" + arg);
			}

			if (configPath != null) {
				throw new IllegalArgumentException("--config 不能重复指定");
			}

			String value = arg.substring("--config=".length()).trim();
			if (value.isEmpty()) {
				throw new IllegalArgumentException("--config 路径不能为空");
			}
			configPath = Path.of(value);
		}
		return configPath;
	}

}