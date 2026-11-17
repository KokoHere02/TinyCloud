package org.tiny.mq.broker.namesrv;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.config.BrokerConfig;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.common.protocol.*;
import org.tiny.mq.common.protocol.request.*;
import org.tiny.mq.common.protocol.response.QueryTopicRouteResponse;
import org.tiny.mq.namesrv.NameServerApplication;
import org.tiny.mq.namesrv.config.NameServerConfig;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;
import static org.junit.Assert.*;

public class BrokerRegistrationIntegrationTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test public void registersUpdatesRejoinsAfterRestartAndUnregisters() throws Exception {
        NameServerConfig serverConfig = new NameServerConfig();
        serverConfig.setBrokerHeartbeatTimeoutMillis(2000);
        serverConfig.setScanIntervalMillis(100);
        NameServerApplication server = new NameServerApplication(0, serverConfig);
        server.start();
        int port = server.getLocalPort();
        BrokerConfig config = new BrokerConfig();
        config.setHeartbeatIntervalMillis(100);
        config.setRetryIntervalMillis(100);
        NameServerClient client = new NameServerClient("127.0.0.1", port, 1000);
        DefaultMessageStore store = new DefaultMessageStore();
        TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(directory.getRoot().toPath()));
        manager.load();
        manager.createTopic("initial", 1);
        BrokerRegistrationService service = new BrokerRegistrationService(config, client, "instance", manager);
        RemotingClient query = null;
        try {
            service.start();
            query = new RemotingClient("127.0.0.1", port); query.connect();
            RemotingClient firstQuery = query;
            await(() -> routeCount(firstQuery, "initial") == 1);
            BrokerProcessor processor = new BrokerProcessor(store, new InMemoryConsumerOffsetStore(), manager, service::onTopicChanged);
            CreateTopicRequest request = new CreateTopicRequest();
            request.setTopic("new-topic"); request.setQueueCount(2);
            assertEquals(ResponseCode.SUCCESS, (int) processor.process(new RemotingCommand(RequestCode.CREATE_TOPIC, 1L, JsonCodec.encode(request))).getCode());
            await(() -> routeCount(firstQuery, "new-topic") == 1);
            query.close(); query = null;
            server.close();
            server = new NameServerApplication(port, serverConfig); server.start();
            query = new RemotingClient("127.0.0.1", port); query.connect();
            RemotingClient secondQuery = query;
            await(() -> routeCount(secondQuery, "new-topic") == 1);
            service.close();
            await(() -> routeCount(secondQuery, "new-topic") == 0);
            assertThrows(IllegalStateException.class, service::start);
        } finally {
            try { service.close(); } finally {
                try { if (query != null) query.close(); } finally { try { server.close(); } finally { store.close(); } }
            }
        }
    }

    @Test public void clientExposesResponseCodeAndRejectsUseAfterClose() throws Exception {
        NameServerApplication server = new NameServerApplication(0, new NameServerConfig()); server.start();
        NameServerClient client = new NameServerClient("127.0.0.1", server.getLocalPort(), 1000);
        try {
            client.connect();
            BrokerHeartbeatRequest request = new BrokerHeartbeatRequest();
            request.setBrokerName("missing"); request.setBrokerInstanceId("id");
            NameServerException failure = assertThrows(NameServerException.class, () -> client.heartbeat(request));
            assertEquals(ResponseCode.BROKER_NOT_REGISTERED, failure.getResponseCode());
            assertTrue(failure.getMessage().contains("Broker 未注册或注册已过期"));
            assertTrue(failure.getMessage().contains("Broker 尚未注册或已过期"));
            client.disconnect(); client.connect();
            client.close();
            assertThrows(IllegalStateException.class, client::connect);
        } finally { try { client.close(); } finally { server.close(); } }
    }

    @Test public void errorCodesProduceUsefulMessagesEvenWithoutValidDetails() {
        int[] codes = {ResponseCode.INVALID_REQUEST, ResponseCode.BROKER_NOT_REGISTERED,
            ResponseCode.BROKER_INSTANCE_CONFLICT, ResponseCode.SERVER_BUSY,
            ResponseCode.INTERNAL_ERROR, ResponseCode.SYSTEM_ERROR, 999};
        String[] messages = {"请求参数或格式不合法", "Broker 未注册或注册已过期",
            "Broker 名称或实例冲突", "NameServer 繁忙", "NameServer 内部错误", "NameServer 内部错误", "未知错误"};
        for (int i = 0; i < codes.length; i++) {
            NameServerException error = NameServerException.fromResponse(new RemotingCommand(codes[i], 1L, null));
            assertEquals(codes[i], error.getResponseCode());
            assertTrue(error.getMessage(), error.getMessage().contains(messages[i]));
        }
        NameServerException malformed = NameServerException.fromResponse(new RemotingCommand(
            ResponseCode.SERVER_BUSY, 1L, new byte[] { '{' }));
        assertTrue(malformed.getMessage().contains("NameServer 繁忙"));
        NameServerException detailed = NameServerException.fromResponse(new RemotingCommand(
            ResponseCode.INVALID_REQUEST, 1L, JsonCodec.encode("topic 不能为空")));
        assertTrue(detailed.getMessage().contains("topic 不能为空"));
    }

    private static int routeCount(RemotingClient client, String topic) {
        try {
            QueryTopicRouteRequest request = new QueryTopicRouteRequest(); request.setTopic(topic);
            RemotingCommand response = client.invokeSync(RequestCode.QUERY_TOPIC_ROUTE, JsonCodec.encode(request), 1000);
            return JsonCodec.decode(response.getBody(), QueryTopicRouteResponse.class).getBrokers().size();
        } catch (Exception e) { return -1; }
    }
    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(25);
        }
        fail("condition timed out");
    }
}
