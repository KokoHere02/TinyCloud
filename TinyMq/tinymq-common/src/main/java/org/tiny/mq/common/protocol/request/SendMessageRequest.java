package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/6
 */
public class SendMessageRequest {
	private String topic;
	private Integer queueId;
	private byte[] body;

	public SendMessageRequest() {
	}

	public String getTopic() {
		return topic;
	}

	public void setTopic(String topic) {
		this.topic = topic;
	}

	public Integer getQueueId() {
		return queueId;
	}

	public void setQueueId(Integer queueId) {
		this.queueId = queueId;
	}

	public byte[] getBody() {
		return body;
	}

	public void setBody(byte[] body) {
		this.body = body;
	}

}