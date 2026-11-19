package org.tiny.mq.common.protocol.response;

import java.util.List;

public record QueryConsumerIdsResponse(
	List<String> consumerIds
) {
}
