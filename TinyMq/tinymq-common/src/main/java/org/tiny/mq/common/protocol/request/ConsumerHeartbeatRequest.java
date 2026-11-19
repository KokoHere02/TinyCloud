package org.tiny.mq.common.protocol.request;

public record ConsumerHeartbeatRequest(String group, String consumerId) {}
