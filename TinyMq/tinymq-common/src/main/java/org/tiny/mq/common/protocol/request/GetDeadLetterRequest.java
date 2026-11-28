package org.tiny.mq.common.protocol.request;

public record GetDeadLetterRequest(String group, String topic, Integer queueId, Long offset) {}
