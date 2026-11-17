package org.tiny.mq.client.consumer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.client.listent.MessageListener;
import org.tiny.mq.common.message.Message;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.request.CommitConsumerOffsetRequest;
import org.tiny.mq.common.protocol.request.PullMessageRequest;
import org.tiny.mq.common.protocol.request.QueryConsumerOffsetRequest;
import org.tiny.mq.common.protocol.response.PullMessageResponse;
import org.tiny.mq.common.protocol.response.QueryConsumerOffsetResponse;
import org.tiny.mq.remoting.codec.JsonCodec;

/**
 * @author hch
 * @date 2026/11/6
 */
public class Consumer implements AutoCloseable{

	private final String group;
	private final BrokerClient client;
	private final boolean ownsClient;
	private volatile State state = State.NEW;


	private final List<Subscription> subscriptions = new ArrayList<>();
	private final ThreadLocal<Boolean> consumerThread =
		ThreadLocal.withInitial(() -> false);


	private final ExecutorService executor =
		Executors.newVirtualThreadPerTaskExecutor();

	/** 使用外部管理的连接；调用方负责启动和关闭该连接。 */
	public Consumer(String group, BrokerClient client) {
		this.group = group;
		this.client = java.util.Objects.requireNonNull(client, "client");
		this.ownsClient = false;
	}

	public Consumer(String host, int port, String group, long timeoutMillis) {
		this.group = group;
		this.client = new BrokerClient(host, port, timeoutMillis);
		this.ownsClient = true;
	}

	public synchronized void connect() throws Exception {
		if (state != State.NEW) {
			throw new IllegalStateException("Consumer 只能启动一次");
		}

		if (ownsClient) {
			client.start();
		}
		state = State.STARTED;

		for (Subscription subscription : subscriptions) {
			executor.submit(() -> {
				consumerThread.set(true);
				try {
					consume(subscription);
				} finally {
					consumerThread.remove();
				}
			});
		}

	}

	public PullMessageResponse pull(
		String topic,
		int queueId,
		long offset,
		int maxCount
	) throws Exception {
		PullMessageRequest request = new PullMessageRequest();
		request.setOffset(offset);
		request.setMaxCount(maxCount);
		request.setTopic(topic);
		request.setQueueId(queueId);
		RemotingCommand response = client.request(RequestCode.PULL_MESSAGE, request);
		return JsonCodec.decode(response.getBody(), PullMessageResponse.class);
	}

	public void commitOffset(
		String topic,
		int queueId,
		long nextOffset
	) throws Exception {
		CommitConsumerOffsetRequest commitRequest = new CommitConsumerOffsetRequest();
		commitRequest.setGroup(group);
		commitRequest.setTopic(topic);
		commitRequest.setQueueId(queueId);
		commitRequest.setNextOffset(nextOffset);
		client.request(RequestCode.COMMIT_CONSUMER_OFFSET, commitRequest);
	}

	public QueryConsumerOffsetResponse queryOffset(
		String topic,
		Integer queueId
	) throws Exception {
		QueryConsumerOffsetRequest request = new QueryConsumerOffsetRequest(group, topic, queueId);
		RemotingCommand response = client.request(RequestCode.QUERY_CONSUMER_OFFSET, request);
		return JsonCodec.decode(response.getBody(), QueryConsumerOffsetResponse.class);
	}

	public synchronized void subscribe(String topic, int queueId, int maxCount, MessageListener listener) throws Exception {
		if (state != State.NEW) {
			throw new IllegalStateException("只能在启动前添加订阅");
		}

		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}

		if (queueId < 0 || maxCount <= 0) {
			throw new IllegalArgumentException("queueId 或 maxCount 不合法");
		}
		Objects.requireNonNull(listener, "listener");
		boolean duplicated = subscriptions.stream()
			.anyMatch(subscription ->
				subscription.topic().equals(topic)
					&& subscription.queueId() == queueId
			);
		if (duplicated) {
			throw new IllegalArgumentException(
				"不能重复订阅同一个队列：" + topic + ", queueId=" + queueId
			);
		}

		subscriptions.add(
			new Subscription(topic, queueId, maxCount, listener)
		);
	}

	private void consume(Subscription subscription) {
		String topic = subscription.topic();
		int queueId = subscription.queueId();

		while (state == State.STARTED
			&& !Thread.currentThread().isInterrupted()) {
			// 拉取、处理、提交位点
			try {
				long offset = queryOffset(topic, queueId).getNextOffset();
				PullMessageResponse response = pull(
					topic,
					queueId,
					offset,
					subscription.maxCount()
				);

				if (response.getMessages().isEmpty()) {
					Thread.sleep(1000);
					continue;
				}

				for (Message message : response.getMessages()) {
					if (state != State.STARTED || Thread.currentThread().isInterrupted()) {
						return;
					}

					// 处理失败会抛异常，不会提交该消息的位点。
					subscription.listener().onMessage(message);

					// 成功后提交下一条消息的 offset。
					commitOffset(topic, queueId, offset + 1);
					offset++;
				}

			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			} catch (Exception e) {
				e.printStackTrace();

				// 处理失败或请求失败，稍等后重新查询位点并重试。
				try {
					Thread.sleep(1000);
				} catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					return;
				}
			}

		}
	}

	@Override
	public void close() throws Exception {
		if (consumerThread.get()) {
			throw new IllegalStateException(
				"不能在消息监听器中调用 close()，请由外部线程关闭"
			);
		}
		
		synchronized (this) {
			if (state == State.CLOSED) {
				return;
			}
			state = State.CLOSED;
		}
		executor.shutdownNow();
		try {
			if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("消费任务未能及时退出");
			}
		} finally {
			if (ownsClient) {
				client.close();
			}
		}
	}

	private enum State {
		NEW,       // 尚未启动，可以订阅
		STARTED,   // 正在消费
		CLOSED     // 已关闭，不能再次启动
	}

}
