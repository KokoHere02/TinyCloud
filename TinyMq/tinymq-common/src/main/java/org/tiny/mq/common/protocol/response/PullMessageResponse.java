package org.tiny.mq.common.protocol.response;

import org.tiny.mq.common.message.Message;

import java.util.List;

/**
 * @author hch
 * @date 2026/11/5
 */
public class PullMessageResponse {

	private List<Message> messages;
	private long nextOffset;

	public PullMessageResponse() {
	}

	public PullMessageResponse(List<Message> messages, long nextOffset) {
		this.messages = messages;
		this.nextOffset = nextOffset;
	}

	public List<Message> getMessages() {
		return messages;
	}

	public void setMessages(List<Message> messages) {
		this.messages = messages;
	}

	public long getNextOffset() {
		return nextOffset;
	}

	public void setNextOffset(long nextOffset) {
		this.nextOffset = nextOffset;
	}

}