package org.tiny.mq.client.selector;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * @author hch
 * @date 2026/11/17
 */
public final class QueueSelector {

	private final ConcurrentMap<String, AtomicLong> sequences =
		new ConcurrentHashMap<>();

	public MessageQueue select(String topic, List<MessageQueue> queues) throws Exception {
		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		if (queues == null || queues.isEmpty()) {
			throw new IllegalArgumentException(
				"Topic 暂无可用队列：" + topic
			);
		}
		AtomicLong counter = sequences.computeIfAbsent(
			topic,
			key -> new AtomicLong()
		);
		long sequence = counter.getAndIncrement();
		int index = (int) Math.floorMod(sequence, (long) queues.size());
		return queues.get(index);
	}
}