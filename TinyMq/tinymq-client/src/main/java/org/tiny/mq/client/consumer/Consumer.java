package org.tiny.mq.client.consumer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.client.internal.BrokerClientCache;
import org.tiny.mq.client.listent.MessageListener;
import org.tiny.mq.client.namesrv.NameServerClient;
import org.tiny.mq.client.selector.MessageQueue;
import org.tiny.mq.common.message.Message;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.request.CommitConsumerOffsetRequest;
import org.tiny.mq.common.protocol.request.MoveToDlqRequest;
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
	private final NameServerClient nameServerClient;
	private final BrokerClientCache brokerClients;
	private static final Logger LOGGER = Logger.getLogger(Consumer.class.getName());
	private static final long HEARTBEAT_INTERVAL_SECONDS = 10;
	private final String consumerId = UUID.randomUUID().toString();
	private List<String> registeredTopics;
	private final QueueAllocator queueAllocator = new QueueAllocator();
	private final Map<MessageQueue, QueueTask> runningQueues = new HashMap<>();

	private ConsumerConfig config = ConsumerConfig.DEFAULT;

	private record CachedRoute(List<MessageQueue> queues, long loadedAtNanos) {}

	private static final long ROUTE_TTL_NANOS = TimeUnit.SECONDS.toNanos(30);
	private final Map<String, CachedRoute> topicRoutes = new HashMap<>();


	private record TopicSubscription(String topic, int maxCount, MessageListener listener) {}
	private final List<TopicSubscription> topicSubscriptions = new ArrayList<>();
	private final List<Subscription> subscriptions = new ArrayList<>();
	private final ThreadLocal<Boolean> consumerThread =
		ThreadLocal.withInitial(() -> false);

	private final ExecutorService executor =
		Executors.newVirtualThreadPerTaskExecutor();

	public void setMaxAttempts(int maxAttempts) {
		setConfig(new ConsumerConfig(maxAttempts));
	}

	public synchronized void setConfig(ConsumerConfig config) {
		if (state != State.NEW) throw new IllegalStateException("只能在启动前配置 Consumer");
		this.config = Objects.requireNonNull(config, "config");
	}

	/** 使用外部管理的连接；调用方负责启动和关闭该连接。 */
	public Consumer(String group, BrokerClient client) {
		this(group, Objects.requireNonNull(client, "client"), false, null, 0);
	}

	public Consumer(String host, int port, String group, long timeoutMillis) {
		this(group, new BrokerClient(host, port, timeoutMillis), true, null, 0);
	}

	private Consumer(
		String group,
		BrokerClient client,
		boolean ownsClient,
		NameServerClient nameServerClient,
		long timeoutMillis
	) {
		this.group = group;
		this.ownsClient = ownsClient;
		this.nameServerClient = nameServerClient;
		this.brokerClients = nameServerClient == null ? null : new BrokerClientCache(timeoutMillis);
		this.client = client;
	}

	public static Consumer withNameServer(String host, int port, String group, long timeoutMillis) {
		if (group == null || group.isBlank()) throw new IllegalArgumentException("group 不能为空");
		return new Consumer(group, null, false, new NameServerClient(host, port, timeoutMillis), timeoutMillis);
	}

	private List<MessageQueue> getQueuesForAssignment(String topic) throws Exception{
		CachedRoute cached = topicRoutes.get(topic);
		if (cached != null
			&& System.nanoTime() - cached.loadedAtNanos() < ROUTE_TTL_NANOS) {
			return cached.queues();
		}

		List<MessageQueue> queues = nameServerClient.getQueues(topic);
		if (queues.isEmpty()) {
			topicRoutes.remove(topic);
			return List.of();
		}

		List<MessageQueue> snapshot = List.copyOf(queues);
		topicRoutes.put(topic, new CachedRoute(snapshot, System.nanoTime()));
		return snapshot;
	}

	public synchronized void connect() throws Exception {
		if (state != State.NEW) {
			throw new IllegalStateException("Consumer 只能启动一次");
		}

		try {
			if (nameServerClient != null) {
				nameServerClient.connect();

				registeredTopics = topicSubscriptions.stream().map(TopicSubscription::topic).toList();
				nameServerClient.registerConsumer(group, consumerId, registeredTopics);
				for (TopicSubscription topic : topicSubscriptions) {
					if (getQueuesForAssignment(topic.topic).isEmpty()) {
						throw new IllegalStateException(
							"Topic 暂无可用队列：" + topic.topic()
						);
					}
				}
				state = State.STARTED;
				refreshAssignments();
				executor.submit(this::maintainRegistration);

			} else {
				if (ownsClient) client.start();
				state = State.STARTED;
				for (Subscription subscription : subscriptions) {
					executor.submit(() -> consume(subscription, null));
				}
			}

		} catch (Exception e) {
			try { close(); } catch (Exception closeError) { e.addSuppressed(closeError); }
			throw e;
		}
	}

	private void maintainRegistration() {
		while (state == State.STARTED) {
			try {
				TimeUnit.SECONDS.sleep(HEARTBEAT_INTERVAL_SECONDS);
				if (state != State.STARTED) return;
				if (!nameServerClient.heartbeat(group, consumerId) && state == State.STARTED) {
					nameServerClient.registerConsumer(group, consumerId, registeredTopics);
				}
				refreshAssignments();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			} catch (Exception e) {
				if (state == State.STARTED) LOGGER.log(Level.WARNING, "维护 Consumer 注册失败，下次心跳时重试", e);
			}
		}
	}

	private RemotingCommand request(String address, int code, Object body) throws Exception {
		if (address != null) return brokerClients.request(address, code, body);
		if (client == null) throw new IllegalStateException("按队列号操作需要直连 Broker");
		return client.request(code, body);
	}

	public PullMessageResponse pull(
		String topic,
		int queueId,
		long offset,
		int maxCount
	) throws Exception {
		return pull(null, topic, queueId, offset, maxCount);
	}

	private PullMessageResponse pull(String address, String topic, int queueId, long offset, int maxCount) throws Exception {
		PullMessageRequest request = new PullMessageRequest();
		request.setOffset(offset);
		request.setMaxCount(maxCount);
		request.setTopic(topic);
		request.setQueueId(queueId);
		RemotingCommand response = request(address, RequestCode.PULL_MESSAGE, request);
		return JsonCodec.decode(response.getBody(), PullMessageResponse.class);
	}

	public void commitOffset(
		String topic,
		int queueId,
		long nextOffset
	) throws Exception {
		commitOffset(null, topic, queueId, nextOffset);
	}

	private void commitOffset(String address, String topic, int queueId, long nextOffset) throws Exception {
		CommitConsumerOffsetRequest commitRequest = new CommitConsumerOffsetRequest();
		commitRequest.setGroup(group);
		commitRequest.setTopic(topic);
		commitRequest.setQueueId(queueId);
		commitRequest.setNextOffset(nextOffset);
		request(address, RequestCode.COMMIT_CONSUMER_OFFSET, commitRequest);
	}

	public QueryConsumerOffsetResponse queryOffset(
		String topic,
		Integer queueId
	) throws Exception {
		return queryOffset(null, topic, queueId);
	}

	private QueryConsumerOffsetResponse queryOffset(String address, String topic, Integer queueId) throws Exception {
		QueryConsumerOffsetRequest request = new QueryConsumerOffsetRequest(group, topic, queueId);
		RemotingCommand response = request(address, RequestCode.QUERY_CONSUMER_OFFSET, request);
		return JsonCodec.decode(response.getBody(), QueryConsumerOffsetResponse.class);
	}

	/** 启动时消费该 Topic 分给本实例的队列，同一监听器可能由多个队列并发调用。 */
	public synchronized void subscribe(String topic, int maxCount, MessageListener listener) {
		validateSubscription(topic, maxCount, listener);
		if (nameServerClient == null) throw new IllegalStateException("按 Topic 订阅需要连接 NameServer");
		if (topicSubscriptions.stream().anyMatch(sub -> sub.topic().equals(topic))) {
			throw new IllegalArgumentException("不能重复订阅同一个 Topic：" + topic);
		}
		topicSubscriptions.add(new TopicSubscription(topic, maxCount, listener));
	}

	private void validateSubscription(String topic, int maxCount, MessageListener listener) {
		if (state != State.NEW) throw new IllegalStateException("只能在启动前添加订阅");
		if (topic == null || topic.isBlank()) throw new IllegalArgumentException("topic 不能为空");
		if (maxCount <= 0) throw new IllegalArgumentException("maxCount 必须大于 0");
		Objects.requireNonNull(listener, "listener");
	}

	public synchronized List<MessageQueue> getQueues(String topic) throws Exception {
		if (state != State.STARTED || nameServerClient == null) throw new IllegalStateException("需要先连接 NameServer");
		return nameServerClient.getQueues(topic);
	}

	public synchronized void subscribe(String topic, int queueId, int maxCount, MessageListener listener) throws Exception {
		validateSubscription(topic, maxCount, listener);
		if (client == null) throw new IllegalStateException("按队列号订阅需要直连 Broker");
		if (queueId < 0) throw new IllegalArgumentException("queueId 不合法");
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

	private void consume(Subscription subscription, String address) {
		consumerThread.set(true);
		try {
			consumeLoop(new QueueTask(subscription, address));
		} finally {
			consumerThread.remove();
		}
	}

	private synchronized  void refreshAssignments() throws Exception{
		if (state != State.STARTED) return;

		Map<MessageQueue, TopicSubscription> desired = new HashMap<>();
		for (TopicSubscription topicSubscription : topicSubscriptions) {
			List<MessageQueue> queues = getQueuesForAssignment(topicSubscription.topic);
			List<String> members = nameServerClient.queryConsumerIds(group, topicSubscription.topic());
			for (MessageQueue queue : queueAllocator.allocate(queues, members, consumerId)) {
				desired.put(queue, topicSubscription);
			}
		}
		runningQueues.values().removeIf(task -> task.finished);
		runningQueues.forEach((queue, task) -> {
			if (!desired.containsKey(queue)) {
				task.requestStop();
			}
		});

		for (var entry : desired.entrySet()) {
			MessageQueue queue = entry.getKey();
			if (runningQueues.containsKey(queue)) continue;

			TopicSubscription sub = entry.getValue();
			Subscription subscription = new Subscription(
				queue.topic(), queue.queueId(), sub.maxCount(), sub.listener()
			);
			QueueTask task = new QueueTask(subscription, queue.brokerAddress());
			executor.execute(task);
			runningQueues.put(queue, task);
		}
	}

	private void consumeLoop(QueueTask task) {
		Subscription subscription = task.subscription;
		String address = task.address;
		String topic = subscription.topic();
		int queueId = subscription.queueId();

		long failedOffset = -1;
		int failedAttempts = 0;
		int maxAttempts = config.maxAttempts();
		MoveToDlqRequest pendingMove = null;

		while (state == State.STARTED
			&& !Thread.currentThread().isInterrupted() && !task.stopRequested) {
			// 拉取、处理、提交位点
			try {
				if (pendingMove != null) {
					request(address, RequestCode.MOVE_TO_DLQ, pendingMove);
					pendingMove = null;
					failedOffset = -1;
					failedAttempts = 0;
				}
				long offset = queryOffset(address, topic, queueId).getNextOffset();
				PullMessageResponse response = pull(
					address, topic,
					queueId,
					offset,
					subscription.maxCount()
				);

				if (response.getMessages().isEmpty()) {
					Thread.sleep(1000);
					continue;
				}

				for (Message message : response.getMessages()) {
					if (task.stopRequested || state != State.STARTED || Thread.currentThread().isInterrupted()) {
						return;
					}

					try {
						subscription.listener().onMessage(message);
					} catch (InterruptedException e) {
						throw e;
					} catch (Exception e) {
						if (failedOffset != offset) {
							failedOffset = offset;
							failedAttempts = 0;
						}
						if (failedAttempts < Integer.MAX_VALUE) failedAttempts++;
						LOGGER.warning("消息处理失败，topic=" + topic
							+ ", queueId=" + queueId
							+ ", offset=" + offset
							+ ", attempts=" + failedAttempts);
						if (maxAttempts > 0 && failedAttempts >= maxAttempts) {
							String failure = e.toString();
							pendingMove = new MoveToDlqRequest(group, topic, queueId, offset, failedAttempts,
								failure.substring(0, Math.min(failure.length(), MoveToDlqRequest.MAX_FAILURE_LENGTH)));
							break;
						}
						throw e;
					}

					failedOffset = -1;
					failedAttempts = 0;

					// 成功后提交下一条消息的 offset。
					commitOffset(address, topic, queueId, offset + 1);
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
		try (BrokerClient direct = ownsClient ? client : null;
		     NameServerClient namesrv = nameServerClient;
		     BrokerClientCache brokers = brokerClients) {
			executor.shutdownNow();
			if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("消费任务未能及时退出");
			}
			if (registeredTopics != null) {
				try { nameServerClient.unregisterConsumer(group, consumerId); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); throw e; }
				catch (Exception e) { LOGGER.log(Level.WARNING, "Consumer 注销失败，注册记录将超时过期", e); }
			}
		}
	}

	private enum State {
		NEW,       // 尚未启动，可以订阅
		STARTED,   // 正在消费
		CLOSED     // 已关闭，不能再次启动
	}

	private final class QueueTask implements Runnable {
		private final Subscription subscription;
		private final String address;

		private volatile boolean stopRequested;
		private volatile boolean finished;

		QueueTask(Subscription subscription, String address) {
			this.subscription = subscription;
			this.address = address;
		}

		void requestStop() {
			stopRequested = true;
		}

		@Override
		public void run() {
			consumerThread.set(true);
			try {
				consumeLoop(this);
			} finally {
				consumerThread.remove();
				finished = true;
			}

		}

	}

}
