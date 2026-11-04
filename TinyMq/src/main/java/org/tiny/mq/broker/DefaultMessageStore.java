package org.tiny.mq.broker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.tiny.mq.common.Message;
import org.tiny.mq.common.TopicNotFoundException;

/**
 * @author hch
 * @date 2026/11/3
 */
public class DefaultMessageStore implements MessageStore{


	private final ConcurrentHashMap<String, List<Message>> messageStore = new ConcurrentHashMap<>();
	@Override
	public void createTopic(String topic) {
			messageStore.computeIfAbsent(topic,
				key -> Collections.synchronizedList(new ArrayList<>()));
	}

	@Override
	public long append(Message message) {
		String topic = message.getTopic();
		List<Message> messages = messageStore.get(topic);
		if (messages == null) {
			throw new TopicNotFoundException("Not have topic："+topic);
		}
		synchronized (messages) {
			messages.add(message);
			return messages.size() - 1;
		}
	}

	@Override
	public List<Message> read(String topic, int offset, int maxCount) {
		List<Message> messages = messageStore.get(topic);
		if (messages == null) {
			throw new TopicNotFoundException("Topic 不存在：" + topic);
		}
		if (offset < 0 || maxCount <= 0) {
			throw new IllegalArgumentException("offset 或 maxCount 不合法");
		}

		synchronized (messages) {
			if (offset >= messages.size()) {
				return Collections.emptyList();
			}
			int end = offset + Math.min(maxCount, messages.size() - offset);
			return new ArrayList<>(messages.subList(offset, end));
		}

	}

}