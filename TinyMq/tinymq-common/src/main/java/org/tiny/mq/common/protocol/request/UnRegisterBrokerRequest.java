package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/14
 */
public class UnRegisterBrokerRequest {

	private String brokerName;
	private String brokerInstanceId;

	public UnRegisterBrokerRequest() {
	}

	public UnRegisterBrokerRequest(String brokerName, String brokerInstanceId) {
		this.brokerName = brokerName;
		this.brokerInstanceId = brokerInstanceId;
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