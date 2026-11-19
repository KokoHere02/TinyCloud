package org.tiny.mq.namesrv.route;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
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
	private record ConsumerKey(String group, String consumerId) {
		ConsumerKey {
			if (group == null || group.isBlank() || consumerId == null || consumerId.isBlank())
				throw new IllegalArgumentException("group 和 consumerId 不能为空");
		}
	}
	private final Map<ConsumerKey, ConsumerRegistration> consumers = new HashMap<>();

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
		if (existing != null && isExpired(existing.lastHeartbeatTime(), now)) {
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
		if (existing == null || isExpired(existing.lastHeartbeatTime(), now)) {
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

	public synchronized void registerConsumer(String group, String consumerId, List<String> topics) {
		ConsumerKey key = new ConsumerKey(group, consumerId);
		if (topics == null) throw new IllegalArgumentException("topics 不能为空");
		Set<String> snapshot = new HashSet<>();
		for (String topic : topics) {
			if (topic == null || topic.isBlank()) throw new IllegalArgumentException("topic 不能为空");
			if (!snapshot.add(topic)) throw new IllegalArgumentException("topic 重复：" + topic);
		}
		consumers.put(key, new ConsumerRegistration(Set.copyOf(snapshot), clock.getAsLong()));
	}

	/** 返回 false 表示成员未注册或已过期，需要重新提交订阅。 */
	public synchronized boolean consumerHeartbeat(String group, String consumerId) {
		ConsumerKey key = new ConsumerKey(group, consumerId);
		ConsumerRegistration member = consumers.get(key);
		long now = clock.getAsLong();
		if (member == null || isConsumerExpired(member, now)) {
			consumers.remove(key);
			return false;
		}
		consumers.put(key, new ConsumerRegistration(member.topics(), now));
		return true;
	}

	public synchronized void unregisterConsumer(String group, String consumerId) {
		consumers.remove(new ConsumerKey(group, consumerId));
	}

	public synchronized List<String> queryConsumerIds(String group, String topic) {
		if (group == null || group.isBlank()) throw new IllegalArgumentException("group 不能为空");
		if (topic == null || topic.isBlank()) throw new IllegalArgumentException("topic 不能为空");
		long now = clock.getAsLong();
		return consumers.entrySet().stream()
			.filter(entry -> entry.getKey().group().equals(group))
			.filter(entry -> entry.getValue().topics().contains(topic))
			.filter(entry -> !isConsumerExpired(entry.getValue(), now))
			.map(entry -> entry.getKey().consumerId())
			.sorted()
			.toList();
	}

	public synchronized void removeExpiredConsumers() {
		long now = clock.getAsLong();
		consumers.values().removeIf(member -> isConsumerExpired(member, now));
	}

	private boolean isConsumerExpired(ConsumerRegistration member, long now) {
		return now - member.lastHeartbeatTime() >= TimeUnit.MILLISECONDS.toNanos(nameServerConfig.getConsumerHeartbeatTimeoutMillis());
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
			if (isExpired(broker.getValue().lastHeartbeatTime(), now)) continue;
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
		brokers.values().removeIf(broker -> isExpired(broker.lastHeartbeatTime(), now));
	}

	private boolean isExpired(long lastHeartbeatTime, long now) {
		long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(nameServerConfig.getBrokerHeartbeatTimeoutMillis());
		return now - lastHeartbeatTime >= timeoutNanos;
	}

	private static void validateIdentity(String name, String instanceId) {
		if (name == null || name.isBlank() || instanceId == null || instanceId.isBlank())
			throw new IllegalArgumentException("brokerName 和 brokerInstanceId 不能为空");
	}

}
