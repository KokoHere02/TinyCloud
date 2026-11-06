package org.tiny.mq.broker.offset;

/**
 * @author hch
 * @date 2026/11/6
 */
public interface ConsumerOffsetStore {

	long queryOffset(String group, String topic, int queueId);

	void commitOffset(String group, String topic, int queueId, long nextOffset);
}
