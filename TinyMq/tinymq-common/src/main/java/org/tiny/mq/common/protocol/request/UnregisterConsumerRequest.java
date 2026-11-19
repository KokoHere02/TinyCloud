package org.tiny.mq.common.protocol.request;

public record UnregisterConsumerRequest(String group, String consumerId) {}
