package org.tiny.mq.client.consumer;

import org.tiny.mq.client.listent.MessageListener;

public record Subscription(
    String topic,
    int queueId,
    int maxCount,
    MessageListener listener
) {
}