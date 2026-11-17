package org.tiny.mq.namesrv;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import org.tiny.mq.common.protocol.*;
import org.tiny.mq.common.protocol.request.*;
import org.tiny.mq.common.protocol.response.QueryTopicRouteResponse;
import org.tiny.mq.namesrv.config.NameServerConfig;
import org.tiny.mq.namesrv.handle.NameServerHandler;
import org.tiny.mq.namesrv.processor.NameServerProcessor;
import org.tiny.mq.namesrv.route.RouteManager;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;
import org.tiny.mq.remoting.transport.RemotingServer;
import static org.junit.Assert.*;

public class NameServerIntegrationTest {
    @Test public void handlesRequestsAndReportsProtocolErrorsOverTcp() throws Exception {
        NameServerProcessor processor = new NameServerProcessor(new RouteManager(new NameServerConfig()));
        RemotingServer server = new RemotingServer(0, () -> new NameServerHandler(processor, Runnable::run));
        RemotingClient client = null;
        try {
            server.start();
            client = new RemotingClient("127.0.0.1", server.getLocalPort());
            client.connect();
            RegisterBrokerRequest register = new RegisterBrokerRequest();
            register.setBrokerName("broker"); register.setBrokerInstanceId("one"); register.setBrokerAddress("host:9876");
            TopicRouteInfo topic = new TopicRouteInfo(); topic.setTopic("orders"); topic.setQueueCount(2);
            register.setTopics(List.of(topic));
            assertEquals(ResponseCode.SUCCESS, (int) client.invokeSync(RequestCode.REGISTER_BROKER, JsonCodec.encode(register), 5000).getCode());
            QueryTopicRouteRequest query = new QueryTopicRouteRequest(); query.setTopic("orders");
            RemotingCommand response = client.invokeSync(RequestCode.QUERY_TOPIC_ROUTE, JsonCodec.encode(query), 5000);
            assertEquals(1, JsonCodec.decode(response.getBody(), QueryTopicRouteResponse.class).getBrokers().size());
            assertEquals(ResponseCode.INVALID_REQUEST, (int) client.invokeSync(RequestCode.REGISTER_BROKER, "null".getBytes(StandardCharsets.UTF_8), 5000).getCode());
            assertEquals(ResponseCode.INVALID_REQUEST, (int) client.invokeSync(RequestCode.QUERY_TOPIC_ROUTE, JsonCodec.encode(new QueryTopicRouteRequest()), 5000).getCode());
            BrokerHeartbeatRequest heartbeat = new BrokerHeartbeatRequest();
            heartbeat.setBrokerName("missing"); heartbeat.setBrokerInstanceId("one");
            assertEquals(ResponseCode.BROKER_NOT_REGISTERED, (int) client.invokeSync(RequestCode.BROKER_HEARTBEAT, JsonCodec.encode(heartbeat), 5000).getCode());
            UnRegisterBrokerRequest unregister = new UnRegisterBrokerRequest("broker", "other");
            assertEquals(ResponseCode.BROKER_INSTANCE_CONFLICT, (int) client.invokeSync(RequestCode.UNREGISTER_BROKER, JsonCodec.encode(unregister), 5000).getCode());
        } finally {
            try { if (client != null) client.close(); } finally { server.close(); }
        }
    }
}
