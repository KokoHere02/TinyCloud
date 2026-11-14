package org.tiny.mq.namesrv.route;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.TopicRouteInfo;
import org.tiny.mq.namesrv.config.NameServerConfig;
import static org.junit.Assert.*;

public class RouteManagerTest {
    private RegisterBrokerRequest registration(String id) {
        RegisterBrokerRequest request = new RegisterBrokerRequest();
        request.setBrokerName("broker"); request.setBrokerInstanceId(id);
        request.setBrokerAddress("localhost:9876");
        TopicRouteInfo topic = new TopicRouteInfo(); topic.setTopic("orders"); topic.setQueueCount(2);
        request.setTopics(List.of(topic));
        return request;
    }

    @Test public void expiryFiltersRoutesAndAllowsNewInstanceAtBoundary() {
        NameServerConfig config = new NameServerConfig();
        config.setBrokerHeartbeatTimeoutMillis(30_000);
        AtomicLong time = new AtomicLong(100);
        RouteManager routes = new RouteManager(config, time::get);
        routes.registerBroker(registration("old"));
        time.addAndGet(TimeUnit.MILLISECONDS.toNanos(29_999));
        assertEquals(1, routes.queryTopicRoute("orders").size());
        assertThrows(BrokerInstanceConflictException.class, () -> routes.registerBroker(registration("new")));
        time.addAndGet(TimeUnit.MILLISECONDS.toNanos(1));
        assertTrue(routes.queryTopicRoute("orders").isEmpty());
        routes.registerBroker(registration("new"));
        assertThrows(BrokerInstanceConflictException.class, () -> routes.unregisterBroker("broker", "old"));
        assertEquals(1, routes.queryTopicRoute("orders").size());
        time.addAndGet(TimeUnit.MILLISECONDS.toNanos(30_000));
        routes.removeExpiredBrokers();
        assertThrows(BrokerNotRegisteredException.class, () -> routes.heartbeat("broker", "new"));
    }

    @Test public void heartbeatRefreshesTimeoutAndConfigRejectsInvalidValues() {
        NameServerConfig config = new NameServerConfig();
        assertThrows(IllegalArgumentException.class, () -> config.setBrokerHeartbeatTimeoutMillis(0));
        assertThrows(IllegalArgumentException.class, () -> config.setBrokerHeartbeatTimeoutMillis(Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> config.setScanIntervalMillis(-1));
        AtomicLong time = new AtomicLong();
        RouteManager routes = new RouteManager(config, time::get);
        routes.registerBroker(registration("one"));
        time.addAndGet(TimeUnit.SECONDS.toNanos(29));
        routes.heartbeat("broker", "one");
        time.addAndGet(TimeUnit.SECONDS.toNanos(29));
        routes.removeExpiredBrokers();
        assertEquals(1, routes.queryTopicRoute("orders").size());
        routes.unregisterBroker("missing", "one");
        assertThrows(IllegalArgumentException.class, () -> routes.queryTopicRoute(" "));
    }
}
