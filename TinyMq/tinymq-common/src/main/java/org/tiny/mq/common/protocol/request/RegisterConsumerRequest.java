package org.tiny.mq.common.protocol.request;

import java.util.List;

public record RegisterConsumerRequest(String group, String consumerId, List<String> topics) {}
