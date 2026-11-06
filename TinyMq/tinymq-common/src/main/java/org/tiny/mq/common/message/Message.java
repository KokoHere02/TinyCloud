package org.tiny.mq.common.message;

/**
 * @author hch
 * @date 2026/11/3
 */
public class Message {

	private String topic;

	private byte[] body;

	public Message() {
	}

	public Message(String topic, byte[] body) {
		this.topic = topic;
		this.body = body;
	}

	public String getTopic() {
		return topic;
	}

	public void setTopic(String topic) {
		this.topic = topic;
	}

	public byte[] getBody() {
		return body;
	}

	public void setBody(byte[] body) {
		this.body = body;
	}

}