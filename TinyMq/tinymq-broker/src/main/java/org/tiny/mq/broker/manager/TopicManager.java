package org.tiny.mq.broker.manager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.tiny.mq.broker.store.MessageStore;
import org.tiny.mq.broker.store.TopicMetadataStore;

import static org.tiny.mq.common.protocol.ProtocolLimits.*;

/**
 * @author hch
 * @date 2026/11/9
 */
public class TopicManager {

	private final MessageStore messageStore;
	private final TopicMetadataStore metadataStore;
	private enum State { NEW, READY, FAILED }
	private State state = State.NEW;

	public TopicManager(MessageStore messageStore, TopicMetadataStore metadataStore) {
		this.messageStore = messageStore;
		this.metadataStore = metadataStore;
	}

	private final Map<String, TopicMetadata> topics = new LinkedHashMap<>();

	public synchronized void load() throws IOException {
		if (state != State.NEW) {
			throw new IllegalStateException("Topic 管理器已经加载或不可用");
		}
		List<TopicMetadata> loaded = metadataStore.load();
		state = State.FAILED;
		for (TopicMetadata metadata : loaded) {
			messageStore.recoverTopic(metadata.name(), metadata.queueCount());
			topics.put(metadata.name(), metadata);
		}
		state = State.READY;

	}

	public synchronized List<TopicMetadata> snapshotTopics() {
		if (state != State.READY) {
			throw new IllegalArgumentException("Topic 管理器尚未准备好");
		}
		return List.copyOf(topics.values());
	}

	public synchronized void createTopic(String name, int queueCount) throws IOException {
		if (state != State.READY) {
			throw new IllegalStateException("Topic 管理器尚未加载或不可用");
		}
		validate(name, queueCount);
		TopicMetadata existing = topics.get(name);

		if (existing != null) {
			if (existing.queueCount() != queueCount) {
				throw new IllegalArgumentException(
					"Topic 已存在，队列数量不一致：" + name
				);
			}
			return;
		}
		TopicMetadata newTopic = new TopicMetadata(name, queueCount);
		List<TopicMetadata> snapshot = new ArrayList<>(topics.values());
		snapshot.add(newTopic);
		state = State.FAILED;
		// 文件先创建且保持不可见；元数据提交后才开放队列。
		messageStore.prepareTopic(name, queueCount);
		metadataStore.save(snapshot);
		messageStore.publishTopic(name);
		topics.put(name, newTopic);
		state = State.READY;
	}

	private static void validate(String name, int queueCount) {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("Topic 名称不能为空");
		}
		if (queueCount <= 0 || queueCount > MAX_QUEUE_COUNT) {
			throw new IllegalArgumentException("queueCount 超出允许范围");
		}
	}

}
