package org.tiny.mq.common;

/**
 * @author hch
 * @date 2026/11/4
 */
public class PullMessageRequest {
	private String topic;
	private long offset;
	private int maxCount;

	public PullMessageRequest() {
	}

	public PullMessageRequest(String topic, long offset, int maxCount) {
		this.topic = topic;
		this.offset = offset;
		this.maxCount = maxCount;
	}

	public String getTopic() {
		return topic;
	}

	public void setTopic(String topic) {
		this.topic = topic;
	}

	public long getOffset() {
		return offset;
	}

	public void setOffset(long offset) {
		this.offset = offset;
	}

	public int getMaxCount() {
		return maxCount;
	}

	public void setMaxCount(int maxCount) {
		this.maxCount = maxCount;
	}

}