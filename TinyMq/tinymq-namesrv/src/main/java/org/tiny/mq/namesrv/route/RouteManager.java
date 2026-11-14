package org.tiny.mq.namesrv.route;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.tiny.mq.common.protocol.ProtocolLimits;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.TopicRouteInfo;
import org.tiny.mq.common.protocol.response.BrokerRouteInfo;
import org.tiny.mq.namesrv.config.NameServerConfig;

/**
 * @author hch
 * @date 2026/11/13
 */
public class RouteManager {

	private final Map<String, BrokerRegistration> brokers = new HashMap<>();

	private final NameServerConfig nameServerConfig;
	private final LongSupplier clock;

	public RouteManager(NameServerConfig nameServerConfig) {
		this(nameServerConfig, System::nanoTime);
	}

	RouteManager(NameServerConfig nameServerConfig, LongSupplier clock) {
		this.nameServerConfig = Objects.requireNonNull(nameServerConfig, "nameServerConfig");
		this.clock = Objects.requireNonNull(clock, "clock");
	}

	public synchronized void registerBroker(RegisterBrokerRequest request) {
		if (request == null) throw new IllegalArgumentException("请求不能为空");
		String brokerName = request.getBrokerName();
		if (brokerName == null || brokerName.isBlank()) {
			throw new IllegalArgumentException("brokerName 不能为空");
		}
		String brokerAddress = request.getBrokerAddress();
		if (brokerAddress == null || brokerAddress.isBlank()) {
			throw new IllegalArgumentException("brokerAddress 不能为空");
		}
		String brokerInstanceId = request.getBrokerInstanceId();
		if (brokerInstanceId == null || brokerInstanceId.isBlank()) {
			throw new IllegalArgumentException("brokerInstanceId 不能为空");
		}
		List<TopicRouteInfo> topics = request.getTopics();
		if (topics == null) {
			throw new IllegalArgumentException("topics 不能为null");
		}
		BrokerRegistration existing = brokers.get(brokerName);
		long now = clock.getAsLong();
		if (existing != null && isExpired(existing, now)) {
			brokers.remove(brokerName);
			existing = null;
		}
		if (existing != null
			&& !existing.brokerInstanceId().equals(brokerInstanceId)) {
			throw new BrokerInstanceConflictException("brokerName 已被其他实例使用");
		}
		Map<String, Integer> topicQueueCounts = new HashMap<>();
		for (TopicRouteInfo topicInfo : topics) {
			if (topicInfo == null) {
				throw new IllegalArgumentException("topic 信息不能为 null");
			}

			String topic = topicInfo.getTopic();
			int queueCount = topicInfo.getQueueCount();

			if (topic == null || topic.isBlank()) {
				throw new IllegalArgumentException("topic 不能为空");
			}

			if (queueCount <= 0 || queueCount > ProtocolLimits.MAX_QUEUE_COUNT) {
				throw new IllegalArgumentException("queueCount 不合法");
			}

			if (topicQueueCounts.putIfAbsent(topic, queueCount) != null) {
				throw new IllegalArgumentException("topic 重复：" + topic);
			}
		}


		BrokerRegistration brokerRegistration = new BrokerRegistration(
			brokerName,
			brokerInstanceId,
			brokerAddress,
			Map.copyOf(topicQueueCounts),
			now
		);
		brokers.put(brokerName, brokerRegistration);
	}

	public synchronized void heartbeat(
		String brokerName,
		String brokerInstanceId
	) {
		validateIdentity(brokerName, brokerInstanceId);
		BrokerRegistration existing = brokers.get(brokerName);
		long now = clock.getAsLong();
		if (existing == null || isExpired(existing, now)) {
			brokers.remove(brokerName);
			throw new BrokerNotRegisteredException("Broker 尚未注册或已过期");
		}

		if (!existing.brokerInstanceId().equals(brokerInstanceId)) {
			throw new BrokerInstanceConflictException("Broker 实例 ID 不匹配");
		}

		BrokerRegistration updated = new BrokerRegistration(
			existing.brokerName(),
			existing.brokerInstanceId(),
			existing.brokerAddress(),
			existing.topicQueueCounts(),
			now
		);

		brokers.put(brokerName, updated);
	}

	public synchronized void unregisterBroker(
		String brokerName,
		String brokerInstanceId
	) {
		validateIdentity(brokerName, brokerInstanceId);
		BrokerRegistration registration = brokers.get(brokerName);
		if (registration == null) return;
		if (!registration.brokerInstanceId().equals(brokerInstanceId))
			throw new BrokerInstanceConflictException("Broker 实例 ID 不匹配");
		brokers.remove(brokerName);
	}

	public synchronized List<BrokerRouteInfo> queryTopicRoute(String topic) {
		if (topic == null || topic.isBlank()) throw new IllegalArgumentException("topic 不能为空");
		// 遍历当前 Broker，查找包含该 Topic 的路由
		List<BrokerRouteInfo> result = new ArrayList<>();
		long now = clock.getAsLong();
		for (Map.Entry<String, BrokerRegistration> broker : brokers.entrySet()) {
			if (isExpired(broker.getValue(), now)) continue;
			Map<String, Integer> map = broker.getValue().topicQueueCounts();
			Integer queueCount = map.get(topic);
			if (queueCount != null) {
				result.add(new BrokerRouteInfo(broker.getKey(), broker.getValue().brokerAddress(), queueCount));
			}
		}
		return result;
	}

	public synchronized void removeExpiredBrokers() {
		long now = clock.getAsLong();
		brokers.values().removeIf(broker -> isExpired(broker, now));
	}

	private boolean isExpired(BrokerRegistration registration, long now) {
		long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(nameServerConfig.getBrokerHeartbeatTimeoutMillis());
		return now - registration.lastHeartbeatTime() >= timeoutNanos;
	}

	private static void validateIdentity(String name, String instanceId) {
		if (name == null || name.isBlank() || instanceId == null || instanceId.isBlank())
			throw new IllegalArgumentException("brokerName 和 brokerInstanceId 不能为空");
	}

}
