package org.tiny.mq.broker.store;

import java.io.IOException;
import java.util.List;

import org.tiny.mq.common.message.Message;

/**
 * @author hch
 * @date 2026/11/3
 */
public interface MessageStore extends AutoCloseable {

	void createTopic(String topic, int queueCount) throws IOException;
	/** 在元数据保存成功前，准备的队列不对读写请求开放。 */
	void prepareTopic(String topic, int queueCount) throws IOException;
	void publishTopic(String topic) throws IOException;
	void recoverTopic(String topic, int queueCount) throws IOException;
	long append(String topic, int queueId, Message message) throws IOException;
	List<Message> read(String topic, int queueId, int offset, int maxCount) throws IOException;
	long getMaxOffset(String topic, int queueId) throws IOException;
	@Override
	void close() throws IOException;
}
