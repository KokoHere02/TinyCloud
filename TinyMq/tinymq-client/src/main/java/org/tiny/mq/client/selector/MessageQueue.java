package org.tiny.mq.client.selector;

public record MessageQueue(
	String topic,
	String brokerName,
	String brokerAddress,
	int queueId
) {
}
