package org.tiny.mq.common.protocol.response;

/**
 * @author hch
 * @date 2026/11/13
 */
public class BrokerRouteInfo {

	private String brokerName;

	private String brokerAddress;

	/** 该 Topic 在当前 Broker 上的队列数量 */
	private int queueCount;

	public BrokerRouteInfo() {
	}

	public BrokerRouteInfo(String brokerName, String brokerAddress, int queueCount) {
		this.brokerName = brokerName;
		this.brokerAddress = brokerAddress;
		this.queueCount = queueCount;
	}

	public String getBrokerName() {
		return brokerName;
	}

	public void setBrokerName(String brokerName) {
		this.brokerName = brokerName;
	}

	public String getBrokerAddress() {
		return brokerAddress;
	}

	public void setBrokerAddress(String brokerAddress) {
		this.brokerAddress = brokerAddress;
	}

	public int getQueueCount() {
		return queueCount;
	}

	public void setQueueCount(int queueCount) {
		this.queueCount = queueCount;
	}

}