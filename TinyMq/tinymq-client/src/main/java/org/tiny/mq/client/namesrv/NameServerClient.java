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
import org.tiny.mq.common.protocol.request.ConsumerHeartbeatRequest;
import org.tiny.mq.common.protocol.request.QueryConsumerIdsRequest;
import org.tiny.mq.common.protocol.request.RegisterConsumerRequest;
import org.tiny.mq.common.protocol.request.UnregisterConsumerRequest;
import org.tiny.mq.common.protocol.request.QueryTopicRouteRequest;
import org.tiny.mq.common.protocol.response.BrokerRouteInfo;
import org.tiny.mq.common.protocol.response.QueryConsumerIdsResponse;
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

	public List<String> queryConsumerIds(String group, String topic) throws Exception {
		QueryConsumerIdsRequest request = new QueryConsumerIdsRequest(group, topic);
		RemotingCommand response = invoke(RequestCode.QUERY_CONSUMER_IDS, request);
		requireSuccess(response);
		if (response.getBody() == null || response.getBody().length == 0)
			throw new IOException("NameServer 消费者列表响应为空");
		QueryConsumerIdsResponse result = JsonCodec.decode(response.getBody(), QueryConsumerIdsResponse.class);
		if (result == null || result.consumerIds() == null)
			throw new IOException("NameServer 响应缺少 consumerIds");
		return List.copyOf(result.consumerIds());
	}

	private RemotingClient getOrOpenConnection() throws Exception {
		if (remotingClient == null) {
			RemotingClient client = new RemotingClient(host, port);
			client.connect();
			remotingClient = client;
		}
		return remotingClient;
	}

	public void registerConsumer(String group, String consumerId, List<String> topics) throws Exception {
		requireSuccess(invoke(RequestCode.REGISTER_CONSUMER, new RegisterConsumerRequest(group, consumerId, topics)));
	}

	/** false 表示 NameServer 已丢失该成员的注册信息。 */
	public boolean heartbeat(String group, String consumerId) throws Exception {
		RemotingCommand response = invoke(RequestCode.CONSUMER_HEARTBEAT, new ConsumerHeartbeatRequest(group, consumerId));
		if (response.getCode() == ResponseCode.CONSUMER_NOT_REGISTERED) return false;
		requireSuccess(response);
		return true;
	}

	public void unregisterConsumer(String group, String consumerId) throws Exception {
		requireSuccess(invoke(RequestCode.UNREGISTER_CONSUMER, new UnregisterConsumerRequest(group, consumerId)));
	}

	private RemotingCommand invoke(int code, Object request) throws Exception {
		RemotingClient client;
		synchronized (this) {
			if (state != State.STARTED) throw new IllegalStateException("NameServer 客户端未连接或已关闭");
			client = getOrOpenConnection();
		}
		RemotingCommand response;
		try {
			response = client.invokeSync(code, JsonCodec.encode(request), timeoutMillis);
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

		return response;
	}

	private static void requireSuccess(RemotingCommand response) throws IOException {
		if (response.getCode() == ResponseCode.SUCCESS) return;
		String detail = "NameServer 请求失败";
		if (response.getBody() != null && response.getBody().length > 0) {
			try { detail = JsonCodec.decode(response.getBody(), String.class); }
			catch (IOException | RuntimeException ignored) { /* 保留响应码 */ }
		}
		throw new IOException("[code=" + response.getCode() + "] " + detail);
	}

	public QueryTopicRouteResponse queryTopicRoute(String topic) throws Exception {
		if (topic == null || topic.isBlank()) throw new IllegalArgumentException("topic 不能为空");
		QueryTopicRouteRequest request = new QueryTopicRouteRequest();
		request.setTopic(topic);
		RemotingCommand response = invoke(RequestCode.QUERY_TOPIC_ROUTE, request);
		requireSuccess(response);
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
