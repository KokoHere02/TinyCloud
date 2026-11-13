package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/13
 */
public class BrokerHeartbeatRequest {
	/** Broker 的稳定名称 */
	private String brokerName;

	/** Broker 当前进程的实例 ID */
	private String brokerInstanceId;

	public BrokerHeartbeatRequest() {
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

}