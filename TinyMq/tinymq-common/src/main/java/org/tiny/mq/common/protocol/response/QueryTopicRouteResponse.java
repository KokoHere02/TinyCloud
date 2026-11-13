package org.tiny.mq.common.protocol.response;

import java.util.List;

/**
 * @author hch
 * @date 2026/11/13
 */
public class QueryTopicRouteResponse {

	private String topic;

	private List<BrokerRouteInfo> brokers;

	public QueryTopicRouteResponse() {
	}

	public String getTopic() {
		return topic;
	}

	public void setTopic(String topic) {
		this.topic = topic;
	}

	public List<BrokerRouteInfo> getBrokers() {
		return brokers;
	}

	public void setBrokers(List<BrokerRouteInfo> brokers) {
		this.brokers = brokers;
	}

}