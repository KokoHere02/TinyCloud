package org.tiny.mq.broker.store;

import org.tiny.mq.broker.exception.TopicNotFoundException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.tiny.mq.common.message.Message;

import static org.tiny.mq.common.protocol.ProtocolLimits.*;

/**
 * @author hch
 * @date 2026/11/3
 */
public class DefaultMessageStore implements MessageStore{

	private final ConcurrentMap<String, List<List<Message>>> topics =
		new ConcurrentHashMap<>();
	private final ConcurrentMap<String, Integer> prepared = new ConcurrentHashMap<>();

	@Override
	public synchronized void prepareTopic(String topic, int queueCount) {
		if (topic == null || topic.isBlank() || queueCount <= 0 || queueCount > MAX_QUEUE_COUNT) {
			throw new IllegalArgumentException("topic 或 queueCount 不合法");
		}
		if (topics.containsKey(topic) || prepared.putIfAbsent(topic, queueCount) != null) {
			throw new IllegalStateException("Topic 已经打开：" + topic);
		}
	}

	@Override
	public synchronized void publishTopic(String topic) {
		Integer count = prepared.get(topic);
		if (count == null) {
			throw new IllegalStateException("Topic 尚未准备：" + topic);
		}
		createTopic(topic, count);
		prepared.remove(topic);
	}

	@Override
	public void recoverTopic(String topic, int queueCount) {
		createTopic(topic, queueCount);
	}

	@Override
	public void createTopic(String topic, int queueCount) {
		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("topic 或 queueCount 不合法");
		}
		if (queueCount <= 0 || queueCount > MAX_QUEUE_COUNT) {
			throw new IllegalArgumentException("queueCount 超出允许范围");
		}
		topics.compute(topic, (key, existing) -> {
			if (existing != null) {
				if (existing.size() != queueCount) {
					throw new IllegalArgumentException("Topic 已存在，队列数量不一致");
				}
				return existing;
			}

			List<List<Message>> queues = new ArrayList<>(queueCount);
			for (int i = 0; i < queueCount; i++) {
				queues.add(new ArrayList<>());
			}
			return List.copyOf(queues);
		});
	}

	@Override
	public long append(String topic, int queueId, Message message) {
		List<Message> queue = getQueue(topic, queueId);
		synchronized (queue) {
			long offset = queue.size();
			queue.add(message);
			return offset;
		}
	}

	private List<Message> getQueue(String topic, int queueId) {
		List<List<Message>> queues = topics.get(topic);
		if (queues == null) {
			throw new TopicNotFoundException("Topic 不存在：" + topic);
		}
		if (queueId < 0 || queueId >= queues.size()) {
			throw new IllegalArgumentException("队列不存在：" + queueId);
		}
		return queues.get(queueId);
	}

	@Override
	public List<Message> read(String topic, int queueId, int offset, int maxCount) {
		if (offset < 0 || maxCount <= 0) {
			throw new IllegalArgumentException("offset 或 maxCount 不合法");
		}

		List<Message> queue = getQueue(topic, queueId);

		synchronized (queue) {
			if (offset >= queue.size()) {
				return Collections.emptyList();
			}

			int end = offset + Math.min(maxCount, queue.size() - offset);
			return new ArrayList<>(queue.subList(offset, end));
		}

	}

	@Override
	public long getMaxOffset(String topic, int queueId) {
		List<Message> queue = getQueue(topic, queueId);
		synchronized (queue) {
			return queue.size();
		}
	}

	@Override
	public void close() throws IOException {
		
	}

}
