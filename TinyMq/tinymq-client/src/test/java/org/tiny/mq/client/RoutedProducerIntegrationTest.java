package org.tiny.mq.client;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.handler.BrokerHandler;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.client.product.Producer;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.TopicRouteInfo;
import org.tiny.mq.namesrv.NameServerApplication;
import org.tiny.mq.namesrv.config.NameServerConfig;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;
import org.tiny.mq.remoting.transport.RemotingServer;
import static org.junit.Assert.*;

public class RoutedProducerIntegrationTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test public void routesAcrossAllQueuesAndReportsMissingTopic() throws Exception {
        NameServerApplication namesrv = new NameServerApplication(0, new NameServerConfig());
        DefaultMessageStore a = new DefaultMessageStore(), b = new DefaultMessageStore();
        RemotingServer serverA = broker(a, "a"), serverB = broker(b, "b");
        RemotingClient registration = null;
        try {
            namesrv.start(); serverA.start(); serverB.start();
            registration = new RemotingClient("127.0.0.1", namesrv.getLocalPort()); registration.connect();
            register(registration, "a", serverA.getLocalPort());
            register(registration, "b", serverB.getLocalPort());
            try (Producer producer = Producer.withNameServer("127.0.0.1", namesrv.getLocalPort(), 5000)) {
                producer.connect();
                assertThrows(IllegalArgumentException.class, () -> producer.send("missing", new byte[0]));
                assertEquals(4, producer.getQueues("orders").size());
                for (int i = 0; i < 4; i++) {
                    assertEquals(0, producer.send("orders", ("message-" + i).getBytes(StandardCharsets.UTF_8)));
                }
                assertEquals("message-0", text(a, 0)); assertEquals("message-1", text(a, 1));
                assertEquals("message-2", text(b, 0)); assertEquals("message-3", text(b, 1));
            }
        } finally {
            try { if (registration != null) registration.close(); }
            finally { try { serverA.close(); } finally { try { serverB.close(); } finally { try { namesrv.close(); } finally { a.close(); b.close(); } } } }
        }
    }

    private RemotingServer broker(DefaultMessageStore store, String name) throws Exception {
        TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(directory.newFolder(name).toPath()));
        manager.load(); manager.createTopic("orders", 2);
        BrokerProcessor processor = new BrokerProcessor(store, new InMemoryConsumerOffsetStore(), manager);
        return new RemotingServer(0, () -> new BrokerHandler(processor));
    }
    private static void register(RemotingClient client, String name, int port) throws Exception {
        TopicRouteInfo topic = new TopicRouteInfo(); topic.setTopic("orders"); topic.setQueueCount(2);
        RegisterBrokerRequest request = new RegisterBrokerRequest();
        request.setBrokerName(name); request.setBrokerInstanceId(name); request.setBrokerAddress("127.0.0.1:" + port);
        request.setTopics(List.of(topic));
        assertEquals(ResponseCode.SUCCESS, (int) client.invokeSync(RequestCode.REGISTER_BROKER, JsonCodec.encode(request), 5000).getCode());
    }
    private static String text(DefaultMessageStore store, int queueId) throws Exception {
        return new String(store.read("orders", queueId, 0, 1).get(0).getBody(), StandardCharsets.UTF_8);
    }
}
