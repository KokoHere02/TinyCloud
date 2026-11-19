package org.tiny.mq.client;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.tiny.mq.client.consumer.Consumer;
import org.tiny.mq.client.namesrv.NameServerClient;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.RegisterConsumerRequest;
import org.tiny.mq.common.protocol.request.TopicRouteInfo;
import org.tiny.mq.namesrv.config.NameServerConfig;
import org.tiny.mq.namesrv.handle.NameServerHandler;
import org.tiny.mq.namesrv.processor.NameServerProcessor;
import org.tiny.mq.namesrv.route.RouteManager;
import org.tiny.mq.remoting.transport.RemotingServer;
import static org.junit.Assert.*;

public class ConsumerRegistrationIntegrationTest {
    @Test public void consumerWithNoAssignedQueueCanStartAndRemainsRegistered() throws Exception {
        RouteManager routes = new RouteManager(new NameServerConfig());
        TopicRouteInfo orders = new TopicRouteInfo();
        orders.setTopic("orders"); orders.setQueueCount(1);
        RegisterBrokerRequest broker = new RegisterBrokerRequest();
        broker.setBrokerName("broker"); broker.setBrokerAddress("127.0.0.1:9876");
        broker.setBrokerInstanceId("one"); broker.setTopics(List.of(orders));
        routes.registerBroker(broker);
        // 此 ID 排在新实例的 UUID 之前，唯一的队列分给已有成员。
        routes.registerConsumer("g", "!first", List.of("orders"));
        NameServerProcessor processor = new NameServerProcessor(routes);
        RemotingServer server = new RemotingServer(0, () -> new NameServerHandler(processor, Runnable::run));
        try {
            server.start();
            try (Consumer consumer = Consumer.withNameServer("127.0.0.1", server.getLocalPort(), "g", 3000)) {
                consumer.subscribe("orders", 1, message -> {});
                consumer.connect();
                assertEquals(2, routes.queryConsumerIds("g", "orders").size());
            }
            assertEquals(List.of("!first"), routes.queryConsumerIds("g", "orders"));
        } finally {
            server.close();
        }
    }

    @Test public void registersAgainWhenHeartbeatReportsMissingMemberAndUnregistersOnClose() throws Exception {
        var registrations = new LinkedBlockingQueue<RegisterConsumerRequest>();
        RouteManager routes = new RouteManager(new NameServerConfig()) {
            @Override public synchronized void registerConsumer(String group, String id, List<String> topics) {
                super.registerConsumer(group, id, topics);
                registrations.add(new RegisterConsumerRequest(group, id, List.copyOf(topics)));
            }
        };
        NameServerProcessor processor = new NameServerProcessor(routes);
        RemotingServer server = new RemotingServer(0, () -> new NameServerHandler(processor, Runnable::run));
        try {
            server.start();
            int port = server.getLocalPort();
            try (NameServerClient client = new NameServerClient("127.0.0.1", port, 3000)) {
                client.connect();
                client.registerConsumer("g", "manual", List.of("orders", "payments"));
                assertEquals(List.of("orders", "payments"), registrations.remove().topics());
                assertEquals(List.of("manual"), client.queryConsumerIds("g", "orders"));
                assertTrue(client.queryConsumerIds("other", "orders").isEmpty());
                assertTrue(assertThrows(IOException.class, () -> client.queryConsumerIds("g", " "))
                    .getMessage().contains("topic"));
                assertTrue(client.heartbeat("g", "manual"));
                assertFalse(client.heartbeat("other", "manual"));
                assertTrue(assertThrows(IOException.class, () -> client.heartbeat(" ", "manual"))
                    .getMessage().contains("consumerId"));
            }
            RegisterConsumerRequest original;
            try (Consumer consumer = Consumer.withNameServer("127.0.0.1", port, "g", 3000)) {
                consumer.connect();
                original = registrations.remove();
                routes.unregisterConsumer(original.group(), original.consumerId());
                assertEquals(original, registrations.poll(20, TimeUnit.SECONDS));
            }
            assertFalse(routes.consumerHeartbeat(original.group(), original.consumerId()));
        } finally {
            server.close();
        }
    }
}
