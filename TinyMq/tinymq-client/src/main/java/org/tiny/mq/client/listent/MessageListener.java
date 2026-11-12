package org.tiny.mq.client.listent;

import org.tiny.mq.common.message.Message;

/**
 * @author hch
 * @date 2026/11/12
 */
@FunctionalInterface
public interface MessageListener {
	void onMessage(Message message) throws Exception;
}