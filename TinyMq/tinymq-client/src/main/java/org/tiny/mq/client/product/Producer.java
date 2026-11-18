package org.tiny.mq.client.product;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.client.namesrv.NameServerClient;
import org.tiny.mq.client.selector.MessageQueue;
import org.tiny.mq.client.selector.QueueSelector;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.request.CreateTopicRequest;
import org.tiny.mq.common.protocol.request.SendMessageRequest;
import org.tiny.mq.common.protocol.response.BrokerRouteInfo;
import org.tiny.mq.common.protocol.response.SendMessageResponse;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingConnectionException;

public class Producer implements AutoCloseable {
    private final BrokerClient brokerClient;
    private final boolean ownsClient;
    private final NameServerClient nameServerClient;
    private final long timeoutMillis;
    private final QueueSelector queueSelector = new QueueSelector();
    private final Map<String, BrokerClient> brokerClients = new HashMap<>();
    private boolean connected;
    private boolean closed;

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
        this.timeoutMillis = timeoutMillis;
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
        return sendMessage(brokerClient, topic, queueId, body);
    }

    /** NameServer 模式：查询路由并轮询选择队列。 */
    public synchronized long send(String topic, byte[] body) throws Exception {
        requireConnected();
        MessageQueue queue = queueSelector.select(topic, getQueues(topic));
        String address = queue.brokerAddress();
        BrokerClient client = getBrokerClient(address);
        try {
            return sendMessage(client, topic, queue.queueId(), body);
        } catch (RemotingConnectionException | TimeoutException e) {
            brokerClients.remove(address);
            try { client.close(); } catch (Exception closeError) { e.addSuppressed(closeError); }
            throw e;
        }
    }

    private long sendMessage(BrokerClient client, String topic, int queueId, byte[] body) throws Exception {
        SendMessageRequest request = new SendMessageRequest();
        request.setTopic(topic);
        request.setBody(body);
        request.setQueueId(queueId);
        RemotingCommand response = client.request(RequestCode.SEND_MESSAGE, request);
        return JsonCodec.decode(response.getBody(), SendMessageResponse.class).getOffset();
    }

    public synchronized List<MessageQueue> getQueues(String topic) throws Exception {
        requireConnected();
        if (nameServerClient == null) throw new IllegalStateException("该方法需要连接 NameServer");
        List<MessageQueue> queues = new ArrayList<>();
        for (BrokerRouteInfo broker : nameServerClient.queryTopicRoute(topic).getBrokers()) {
            if (broker == null || broker.getBrokerName() == null || broker.getBrokerName().isBlank()
                    || broker.getBrokerAddress() == null || broker.getBrokerAddress().isBlank()
                    || broker.getQueueCount() <= 0 || broker.getQueueCount() > org.tiny.mq.common.protocol.ProtocolLimits.MAX_QUEUE_COUNT) {
                throw new IllegalStateException("NameServer 返回了不合法的 Broker 路由");
            }
            for (int queueId = 0; queueId < broker.getQueueCount(); queueId++) {
                queues.add(new MessageQueue(topic, broker.getBrokerName(), broker.getBrokerAddress(), queueId));
            }
        }
        queues.sort(Comparator.comparing(MessageQueue::brokerName).thenComparingInt(MessageQueue::queueId));
        return List.copyOf(queues);
    }

    private BrokerClient getBrokerClient(String address) throws Exception {
        BrokerClient existing = brokerClients.get(address);
        if (existing != null) return existing;
        URI uri = URI.create("tcp://" + address);
        if (uri.getHost() == null || uri.getPort() < 1 || uri.getPort() > 65535
                || uri.getUserInfo() != null || !uri.getRawPath().isEmpty()
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Broker 地址不合法：" + address);
        }
        BrokerClient client = new BrokerClient(uri.getHost(), uri.getPort(), timeoutMillis);
        try { client.start(); }
        catch (Exception e) {
            try { client.close(); } catch (Exception closeError) { e.addSuppressed(closeError); }
            throw e;
        }
        brokerClients.put(address, client);
        return client;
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
        Exception failure = null;
        List<AutoCloseable> clients = new ArrayList<>(brokerClients.values());
        if (ownsClient) clients.add(brokerClient);
        if (nameServerClient != null) clients.add(nameServerClient);
        for (AutoCloseable client : clients) {
            try { client.close(); }
            catch (Exception e) { if (failure == null) failure = e; else failure.addSuppressed(e); }
        }
        brokerClients.clear();
        if (failure != null) throw failure;
    }
}
