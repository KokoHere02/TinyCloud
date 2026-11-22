package org.tiny.mq.client.product;

import java.net.ConnectException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.client.internal.BrokerClientCache;
import org.tiny.mq.client.namesrv.NameServerClient;
import org.tiny.mq.client.selector.MessageQueue;
import org.tiny.mq.client.selector.QueueSelector;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.request.CreateTopicRequest;
import org.tiny.mq.common.protocol.request.SendMessageRequest;
import org.tiny.mq.common.protocol.response.SendMessageResponse;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingConnectionException;

public class Producer implements AutoCloseable {
    private final BrokerClient brokerClient;
    private final boolean ownsClient;
    private final NameServerClient nameServerClient;
    private final BrokerClientCache brokerClients;
    private final QueueSelector queueSelector = new QueueSelector();
    private boolean connected;
    private boolean closed;

    private static final long ROUTE_TTL_NANOS = TimeUnit.SECONDS.toNanos(30);
    private record CachedRoute(List<MessageQueue> queues, long loadedAtNanos) {}
    private final Map<String, CachedRoute> topicRoutes = new HashMap<>();

    public Producer(String host, int port, long timeoutMillis) {
        this(new BrokerClient(host, port, timeoutMillis), true, null, timeoutMillis);
    }

    /** 外部连接的启动和关闭由调用方负责。 */
    public Producer(BrokerClient client) {
        this(Objects.requireNonNull(client, "client"), false, null, 0);
    }

    private Producer(BrokerClient brokerClient, boolean ownsClient,
                     NameServerClient nameServerClient, long timeoutMillis) {
        this.brokerClient = brokerClient;
        this.ownsClient = ownsClient;
        this.nameServerClient = nameServerClient;
        this.brokerClients = nameServerClient == null ? null : new BrokerClientCache(timeoutMillis);
    }

    private List<MessageQueue> getQueuesForSend(String topic) throws Exception {
        CachedRoute cached = topicRoutes.get(topic);
        if (cached != null && System.nanoTime() - cached.loadedAtNanos() < ROUTE_TTL_NANOS) {
            return cached.queues();
        }
        topicRoutes.remove(topic);
        List<MessageQueue> queues = getQueues(topic);
        if (!queues.isEmpty()) {
            topicRoutes.put(topic, new CachedRoute(List.copyOf(queues), System.nanoTime()));
        }
        return queues;
    }

    public static Producer withBroker(String host, int port, long timeoutMillis) {
        return new Producer(host, port, timeoutMillis);
    }

    public static Producer withNameServer(String host, int port, long timeoutMillis) {
        return new Producer(null, false, new NameServerClient(host, port, timeoutMillis), timeoutMillis);
    }

    public synchronized void connect() throws Exception {
        if (closed || connected) throw new IllegalStateException("Producer 只能连接一次");
        if (nameServerClient != null) nameServerClient.connect();
        else if (ownsClient) brokerClient.start();
        connected = true;
    }

    /** 直连模式：使用调用方指定的队列。 */
    public synchronized long send(String topic, int queueId, byte[] body) throws Exception {
        requireConnected();
        if (brokerClient == null) throw new IllegalStateException("该方法需要直连 Broker");
        return sendMessage(null, topic, queueId, body);
    }

    /** NameServer 模式：查询路由并轮询选择队列。 */
    public synchronized long send(String topic, byte[] body) throws Exception {
        requireConnected();
        MessageQueue queue = queueSelector.select(topic, getQueuesForSend(topic));
	    try {
		    return sendMessage(queue.brokerAddress(), topic, queue.queueId(), body);
	    } catch (ConnectException | RemotingConnectionException | TimeoutException e) {
          topicRoutes.remove(topic);
          throw e;
	    }
    }

    private long sendMessage(String address, String topic, int queueId, byte[] body) throws Exception {
        SendMessageRequest request = new SendMessageRequest();
        request.setTopic(topic);
        request.setBody(body);
        request.setQueueId(queueId);
        RemotingCommand response = address == null
            ? brokerClient.request(RequestCode.SEND_MESSAGE, request)
            : brokerClients.request(address, RequestCode.SEND_MESSAGE, request);
        return JsonCodec.decode(response.getBody(), SendMessageResponse.class).getOffset();
    }

    public synchronized List<MessageQueue> getQueues(String topic) throws Exception {
        requireConnected();
        if (nameServerClient == null) throw new IllegalStateException("该方法需要连接 NameServer");
        return nameServerClient.getQueues(topic);
    }

    public synchronized void createTopic(String topic, int queueCount) throws Exception {
        requireConnected();
        if (brokerClient == null) throw new IllegalStateException("创建 Topic 需要直连 Broker");
        CreateTopicRequest request = new CreateTopicRequest();
        request.setTopic(topic);
        request.setQueueCount(queueCount);
        brokerClient.request(RequestCode.CREATE_TOPIC, request);
    }

    private void requireConnected() {
        if (!connected || closed) throw new IllegalStateException("Producer 未连接或已关闭");
    }

    @Override public synchronized void close() throws Exception {
        if (closed) return;
        closed = true;
        try (BrokerClient direct = ownsClient ? brokerClient : null;
             NameServerClient namesrv = nameServerClient;
             BrokerClientCache brokers = brokerClients) {
            // try-with-resources 会在某个连接关闭失败时继续关闭其余连接。
        }
    }
}
