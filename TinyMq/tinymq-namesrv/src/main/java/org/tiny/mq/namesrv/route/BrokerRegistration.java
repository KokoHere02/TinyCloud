package org.tiny.mq.namesrv.route;

import java.util.Map;

/**
 * @author hch
 * @date 2026/11/13
 */
public record BrokerRegistration(
	String brokerName,
	String brokerInstanceId,
	String brokerAddress,
	Map<String, Integer> topicQueueCounts,
	long lastHeartbeatTime
) {

}