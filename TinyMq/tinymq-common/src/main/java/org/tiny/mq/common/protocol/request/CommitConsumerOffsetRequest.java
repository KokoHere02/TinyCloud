package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/6
 */
public class CommitConsumerOffsetRequest {

	private String group;
	private String topic;
	private Integer queueId;
	private Long nextOffset;

	public CommitConsumerOffsetRequest() {
	}

	public CommitConsumerOffsetRequest(String group, String topic, Integer queueId, Long nextOffset) {
		this.group = group;
		this.topic = topic;
		this.queueId = queueId;
		this.nextOffset = nextOffset;
	}

	public String getGroup() {
		return group;
	}

	public void setGroup(String group) {
		this.group = group;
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

	public Long getNextOffset() {
		return nextOffset;
	}

	public void setNextOffset(Long nextOffset) {
		this.nextOffset = nextOffset;
	}

}