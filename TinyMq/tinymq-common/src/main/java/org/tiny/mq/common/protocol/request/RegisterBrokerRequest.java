package org.tiny.mq.common.protocol.request;

import java.util.List;

/**
 * @author hch
 * @date 2026/11/13
 */
public class RegisterBrokerRequest {

	/** Broker 的稳定名称，例如 broker-a */
	private String brokerName;

	/** 当前 Broker 进程的实例 ID，每次启动时生成 */
	private String brokerInstanceId;

	/** 客户端可以连接的 Broker 地址 */
	private String brokerAddress;

	/** 当前 Broker 上全部 Topic 的路由信息 */
	private List<TopicRouteInfo> topics;

	public RegisterBrokerRequest() {
	}

	public String getBrokerName() {
		return brokerName;
	}

	public void setBrokerName(String brokerName) {
		this.brokerName = brokerName;
	}

	public String getBrokerInstanceId() {
		return brokerInstanceId;
	}

	public void setBrokerInstanceId(String brokerInstanceId) {
		this.brokerInstanceId = brokerInstanceId;
	}

	public String getBrokerAddress() {
		return brokerAddress;
	}

	public void setBrokerAddress(String brokerAddress) {
		this.brokerAddress = brokerAddress;
	}

	public List<TopicRouteInfo> getTopics() {
		return topics;
	}

	public void setTopics(List<TopicRouteInfo> topics) {
		this.topics = topics;
	}

}