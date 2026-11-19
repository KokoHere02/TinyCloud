package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/19
 */
public record QueryConsumerIdsRequest(
	String group,
	String topic
) {

}