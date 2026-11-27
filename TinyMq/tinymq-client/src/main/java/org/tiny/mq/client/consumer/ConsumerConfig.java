package org.tiny.mq.client.consumer;

/** 最大处理次数包含第一次调用监听器。设为 0 表示无限重试。 */
public record ConsumerConfig(int maxAttempts) {

	public static final ConsumerConfig DEFAULT = new ConsumerConfig(3);

	public ConsumerConfig {
		if (maxAttempts < 0) {
			throw new IllegalArgumentException("maxAttempts 不能小于 0");
		}
	}
}
