package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/4
 */
public class PullMessageRequest {
	private String topic;
	private long offset;
	private Integer queueId;
	private int maxCount;

	public PullMessageRequest() {
	}

	public PullMessageRequest(String topic, Integer queueId, long offset, int maxCount) {
		this.topic = topic;
		this.offset = offset;
		this.queueId = queueId;
		this.maxCount = maxCount;
	}

	public Integer getQueueId() {
		return queueId;
	}

	public void setQueueId(Integer queueId) {
		this.queueId = queueId;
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