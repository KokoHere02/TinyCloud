package org.tiny.mq.common.protocol.response;

public record GetDeadLetterResponse(int attempts, String failure, byte[] body) {}
