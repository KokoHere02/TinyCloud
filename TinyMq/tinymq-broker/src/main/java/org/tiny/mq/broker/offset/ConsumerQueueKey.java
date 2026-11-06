package org.tiny.mq.broker.offset;

public record ConsumerQueueKey(String group, String topic, int queueId) {
}
