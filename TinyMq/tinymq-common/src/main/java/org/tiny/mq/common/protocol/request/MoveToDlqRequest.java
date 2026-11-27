package org.tiny.mq.common.protocol.request;

public record MoveToDlqRequest(String group, String topic, Integer queueId, Long offset,
	int attempts, String failure) {

	public static final int MAX_FAILURE_LENGTH = 256;
}
