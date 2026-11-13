package org.tiny.mq.namesrv.route;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.tiny.mq.common.protocol.response.BrokerRouteInfo;

/**
 * @author hch
 * @date 2026/11/13
 */
public class RouteManager {

	private final Map<String, BrokerRegistration> brokers = new HashMap<>();

	public synchronized void registerBroker(RegisterBrokerRequest request) {
		// 校验 brokerName、brokerInstanceId、地址和 Topic 列表
		// 检查同名实例冲突
		// 注册或替换当前实例的完整 Topic 快照
		// 更新最近存活时间
	}

	public synchronized void heartbeat(
		String brokerName,
		String brokerInstanceId
	) {
		// 校验 Broker 是否存在、实例 ID 是否匹配
		// 更新最近存活时间
	}

	public synchronized void unregisterBroker(
		String brokerName,
		String brokerInstanceId
	) {
		// 只有实例 ID 匹配才允许注销
		brokers.remove(brokerName);
	}

	public synchronized List<BrokerRouteInfo> queryTopicRoute(String topic) {
		// 遍历当前 Broker，查找包含该 Topic 的路由
		return List.of();
	}

	public synchronized void removeExpiredBrokers() {
		// 按 NameServer 本地记录的时间移除超时 Broker
	}

}