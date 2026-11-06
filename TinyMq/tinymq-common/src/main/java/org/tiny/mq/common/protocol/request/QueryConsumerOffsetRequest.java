package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/6
 */
public class QueryConsumerOffsetRequest {

	private String group;
	private String topic;
	private Integer queueId;

	public QueryConsumerOffsetRequest() {
	}

	public QueryConsumerOffsetRequest(String group, String topic, Integer queueId) {
		this.group = group;
		this.topic = topic;
		this.queueId = queueId;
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

}