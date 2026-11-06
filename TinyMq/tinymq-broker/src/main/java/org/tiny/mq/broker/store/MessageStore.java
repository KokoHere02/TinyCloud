package org.tiny.mq.broker.store;

import java.util.List;

import org.tiny.mq.common.message.Message;

/**
 * @author hch
 * @date 2026/11/3
 */
public interface MessageStore {

	void createTopic(String topic, int queueCount);
	long append(String topic, int queueId, Message message);
	List<Message> read(String topic, int queueId, int offset, int maxCount);
	int getMaxOffset(String topic, int queueId);
}
