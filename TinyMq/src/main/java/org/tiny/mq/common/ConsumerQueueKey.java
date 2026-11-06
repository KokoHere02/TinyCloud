package org.tiny.mq.common;

public record ConsumerQueueKey(String group, String topic, int queueId) {
}