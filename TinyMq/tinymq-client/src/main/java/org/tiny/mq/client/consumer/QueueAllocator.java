package org.tiny.mq.client.consumer;

import java.util.ArrayList;
import java.util.List;

import org.tiny.mq.client.selector.MessageQueue;

/**
 * @author hch
 * @date 2026/11/19
 */
public class QueueAllocator {

	/** 按队列列表下标轮询分配。调用方传入排序一致的队列和成员列表。 */
	public List<MessageQueue> allocate(
		List<MessageQueue> queues,
		List<String> consumerIds,
		String currentConsumerId
	) {
		int memberIndex = consumerIds.indexOf(currentConsumerId);
		if (memberIndex < 0) {
			return List.of();
		}

		List<MessageQueue> assigned = new ArrayList<>();
		int memberCount = consumerIds.size();
		for (int i = memberIndex; i < queues.size(); i += memberCount) {
			assigned.add(queues.get(i));
		}
		return List.copyOf(assigned);
	}
}
