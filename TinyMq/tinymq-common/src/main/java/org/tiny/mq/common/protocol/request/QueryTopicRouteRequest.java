package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/13
 */
public class QueryTopicRouteRequest {

	private String topic;

	public QueryTopicRouteRequest() {
	}

	public String getTopic() {
		return topic;
	}

	public void setTopic(String topic) {
		this.topic = topic;
	}

}