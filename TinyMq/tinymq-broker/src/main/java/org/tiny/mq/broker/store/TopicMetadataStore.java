package org.tiny.mq.broker.store;

import java.io.IOException;
import java.util.List;

import org.tiny.mq.broker.manager.TopicMetadata;

/**
 * @author hch
 * @date 2026/11/9
 */
public interface TopicMetadataStore {

	List<TopicMetadata> load() throws IOException;

	void save(List<TopicMetadata> topics) throws IOException;
}
