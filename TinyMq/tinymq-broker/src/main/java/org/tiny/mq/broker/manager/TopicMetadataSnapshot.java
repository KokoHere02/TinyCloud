package org.tiny.mq.broker.manager;

import java.util.List;

public record TopicMetadataSnapshot(
    int version,
    List<TopicMetadata> topics
) {
}