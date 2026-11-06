package org.tiny.mq.broker.offset;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * @author hch
 * @date 2026/11/6
 */
public class InMemoryConsumerOffsetStore implements ConsumerOffsetStore  {

	private final ConcurrentMap<ConsumerQueueKey, Long> offsets =
		new ConcurrentHashMap<>();

	@Override
	public long queryOffset(String group, String topic, int queueId) {
		return offsets.getOrDefault(
			new ConsumerQueueKey(group, topic, queueId),
			0L
		);
	}

	@Override
	public void commitOffset(String group, String topic, int queueId, long nextOffset) {
		if (nextOffset < 0) {
			throw new IllegalArgumentException("nextOffset 不能小于 0");
		}
		offsets.merge(new ConsumerQueueKey(group, topic, queueId), nextOffset, Math::max);
	}

}
