package org.tiny.mq.broker;

import java.util.List;

import org.tiny.mq.common.Message;

/**
 * @author hch
 * @date 2026/11/3
 */
public interface MessageStore {

	void createTopic(String topic);
	long append(Message message);
	List<Message> read(String topic, int offset, int maxCount);
}
