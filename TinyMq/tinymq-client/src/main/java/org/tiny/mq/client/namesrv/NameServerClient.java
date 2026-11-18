package org.tiny.mq.client.namesrv;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeoutException;

import org.tiny.mq.client.selector.MessageQueue;
import org.tiny.mq.common.protocol.ProtocolLimits;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.QueryTopicRouteRequest;
import org.tiny.mq.common.protocol.response.BrokerRouteInfo;
import org.tiny.mq.common.protocol.response.QueryTopicRouteResponse;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;
import org.tiny.mq.remoting.transport.RemotingConnectionException;

/**
 * @author hch
 * @date 2026/11/17
 */
public class NameServerClient implements AutoCloseable {

	private enum State { NEW, STARTED, CLOSED }
	private final String host;
	private final int port;
	private final long timeoutMillis;
	private State state = State.NEW;
	private RemotingClient remotingClient;

	public NameServerClient(String host, int port, long timeoutMillis) {
		if (host == null || host.isBlank()) {
			throw new IllegalArgumentException("NameServer host 不能为空");
		}

		if (port < 1 || port > 65535) {
			throw new IllegalArgumentException("NameServer port 不合法");
		}

		if (timeoutMillis <= 0) {
			throw new IllegalArgumentException("请求超时时间必须大于 0");
		}

		this.host = host;
		this.port = port;
		this.timeoutMillis = timeoutMillis;
	}

	public synchronized void connect() throws Exception {
		if (state != State.NEW) throw new IllegalStateException("客户端只能启动一次");
		getOrOpenConnection();
		state = State.STARTED;
	}

	private RemotingClient getOrOpenConnection() throws Exception {
		if (remotingClient == null) {
			RemotingClient client = new RemotingClient(host, port);
			client.connect();
			remotingClient = client;
		}
		return remotingClient;
	}

	public QueryTopicRouteResponse queryTopicRoute(String topic) throws Exception {
		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		QueryTopicRouteRequest request = new QueryTopicRouteRequest();
		request.setTopic(topic);

		RemotingClient client;
		synchronized (this) {
			if (state != State.STARTED) throw new IllegalStateException("NameServer 客户端未连接或已关闭");
			client = getOrOpenConnection();
		}
		RemotingCommand response;
		try {
			response = client.invokeSync(RequestCode.QUERY_TOPIC_ROUTE, JsonCodec.encode(request), timeoutMillis);
		} catch (RemotingConnectionException | TimeoutException e) {
			synchronized (this) {
				if (remotingClient == client) {
					remotingClient = null;
					try { client.close(); } catch (Exception closeError) { e.addSuppressed(closeError); }
				}
			}
			throw e;
		}

		if (response == null || response.getCode() == null) {
			throw new IOException("NameServer 响应缺少状态码");
		}

		if (response.getCode() != ResponseCode.SUCCESS) {
			throw new IOException(
				"查询 Topic 路由失败，响应码：" + response.getCode()
			);
		}

		if (response.getBody() == null || response.getBody().length == 0) {
			throw new IOException("NameServer 路由响应为空");
		}

		QueryTopicRouteResponse route = JsonCodec.decode(
			response.getBody(),
			QueryTopicRouteResponse.class
		);

		if (route == null || route.getBrokers() == null) {
			throw new IOException("NameServer 路由响应不完整");
		}
		return route;
	}

	public List<MessageQueue> getQueues(String topic) throws Exception {
		List<MessageQueue> queues = new ArrayList<>();
		for (BrokerRouteInfo broker : queryTopicRoute(topic).getBrokers()) {
			if (broker == null || broker.getBrokerName() == null || broker.getBrokerName().isBlank()
				|| broker.getBrokerAddress() == null || broker.getBrokerAddress().isBlank()
				|| broker.getQueueCount() <= 0 || broker.getQueueCount() > ProtocolLimits.MAX_QUEUE_COUNT) {
				throw new IllegalStateException("NameServer 返回了不合法的 Broker 路由");
			}
			for (int queueId = 0; queueId < broker.getQueueCount(); queueId++) {
				queues.add(new MessageQueue(topic, broker.getBrokerName(), broker.getBrokerAddress(), queueId));
			}
		}
		queues.sort(Comparator.comparing(MessageQueue::brokerName).thenComparingInt(MessageQueue::queueId));
		return List.copyOf(queues);
	}

	@Override
	public synchronized void close() throws Exception {
		state = State.CLOSED;
		if (remotingClient != null) {
			RemotingClient client = remotingClient;
			remotingClient = null;
			client.close();
		}
	}

}
