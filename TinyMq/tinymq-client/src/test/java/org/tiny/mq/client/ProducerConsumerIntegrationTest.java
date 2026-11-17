package org.tiny.mq.client;

import java.nio.charset.StandardCharsets;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.handler.BrokerHandler;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.broker.store.MessageStore;
import org.tiny.mq.client.consumer.Consumer;
import org.tiny.mq.client.product.Producer;
import org.tiny.mq.common.protocol.response.PullMessageResponse;
import org.tiny.mq.remoting.transport.RemotingServer;

import static org.junit.Assert.*;

public class ProducerConsumerIntegrationTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void producerSendsAndConsumerPullsAndCommits() throws Exception {
        MessageStore messageStore = new DefaultMessageStore();
        TopicManager topicManager = new TopicManager(messageStore,
            new FileTopicMetadataStore(temporaryFolder.getRoot().toPath()));
        topicManager.load();
        BrokerProcessor processor = new BrokerProcessor(
            messageStore, new InMemoryConsumerOffsetStore(), topicManager);
        RemotingServer server = new RemotingServer(0, () -> new BrokerHandler(processor));
        try {
            server.start();
            int port = server.getLocalPort();
            try (Producer producer = new Producer("127.0.0.1", port, 5000);
                 Consumer consumer = new Consumer("127.0.0.1", port, "test-group", 5000)) {
                producer.connect();
                consumer.connect();

                String topic = "integration-topic";
                byte[] body = "Hello TinyMq".getBytes(StandardCharsets.UTF_8);
                producer.createTopic(topic, 1);
                assertEquals(0L, consumer.queryOffset(topic, 0).getNextOffset());
                assertEquals(0L, producer.send(topic, 0, body));

                PullMessageResponse response = consumer.pull(topic, 0, 0, 10);
                assertEquals(1, response.getMessages().size());
                assertEquals(topic, response.getMessages().get(0).getTopic());
                assertArrayEquals(body, response.getMessages().get(0).getBody());
                assertEquals(1L, response.getNextOffset());

                consumer.commitOffset(topic, 0, response.getNextOffset());
                long committedOffset = consumer.queryOffset(topic, 0).getNextOffset();
                assertEquals(1L, committedOffset);
                assertTrue(consumer.pull(topic, 0, committedOffset, 10).getMessages().isEmpty());

                // 另一个消费组有独立位点，仍然可以从头消费。
                try (Consumer otherGroup = new Consumer("127.0.0.1", port, "other-group", 5000)) {
                    otherGroup.connect();
                    assertEquals(0L, otherGroup.queryOffset(topic, 0).getNextOffset());
                    assertArrayEquals(body, otherGroup.pull(topic, 0, 0, 10)
                        .getMessages().get(0).getBody());
                }
            }
        } finally {
            server.close();
        }
    }
}
