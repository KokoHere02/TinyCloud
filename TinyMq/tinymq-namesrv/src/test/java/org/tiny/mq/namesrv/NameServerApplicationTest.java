package org.tiny.mq.namesrv;

import java.net.ServerSocket;
import java.util.List;
import org.junit.Test;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.TopicRouteInfo;
import org.tiny.mq.namesrv.config.NameServerConfig;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;
import static org.junit.Assert.*;

public class NameServerApplicationTest {
    @Test public void startsHandlesRequestsAndCloses() throws Exception {
        NameServerConfig config = new NameServerConfig();
        config.setScanIntervalMillis(10);
        NameServerApplication application = new NameServerApplication(0, config);
        try {
            application.start();
            assertThrows(IllegalStateException.class, application::start);
            RemotingClient client = new RemotingClient("127.0.0.1", application.getLocalPort());
            try {
                client.connect();
                RegisterBrokerRequest request = new RegisterBrokerRequest();
                request.setBrokerName("broker"); request.setBrokerInstanceId("instance");
                request.setBrokerAddress("localhost:9876"); request.setTopics(List.<TopicRouteInfo>of());
                assertEquals(ResponseCode.SUCCESS, (int) client.invokeSync(RequestCode.REGISTER_BROKER,
                    JsonCodec.encode(request), 5000).getCode());
            } finally { client.close(); }
        } finally { application.close(); }
        application.close();
        assertThrows(IllegalStateException.class, application::start);
    }

    @Test public void bindFailureIsReportedAndApplicationCloses() throws Exception {
        try (ServerSocket occupied = new ServerSocket(0)) {
            NameServerApplication application = new NameServerApplication(occupied.getLocalPort(), new NameServerConfig());
            assertThrows(Exception.class, application::start);
            assertThrows(IllegalStateException.class, application::start);
            application.close();
        }
    }
}
