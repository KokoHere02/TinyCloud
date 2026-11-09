package org.tiny.mq.broker;

import java.nio.file.Path;

import org.tiny.mq.broker.handler.BrokerHandler;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.ConsumerOffsetStore;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.broker.store.MessageStore;
import org.tiny.mq.broker.store.TopicMetadataStore;
import org.tiny.mq.remoting.transport.RemotingServer;

/**
 * @author hch
 * @date 2026/11/9
 */
public class BrokerApplication {

	public static void main(String[] args) throws Exception {
		Path dataDir = Path.of("data");
		MessageStore messageStore = new DefaultMessageStore();
		ConsumerOffsetStore offsetStore = new InMemoryConsumerOffsetStore();
		TopicMetadataStore metadataStore =
			new FileTopicMetadataStore(dataDir);

		TopicManager topicManager =
			new TopicManager(messageStore, metadataStore);

		topicManager.load();

		BrokerProcessor processor =
			new BrokerProcessor(messageStore, offsetStore, topicManager);

		RemotingServer server =
			new RemotingServer(9876, () -> new BrokerHandler(processor));
		server.start();
	}

}