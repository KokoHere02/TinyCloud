package org.tiny.mq.broker.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.tiny.mq.broker.exception.TopicNotFoundException;
import org.tiny.mq.broker.store.file.QueueLog;
import org.tiny.mq.common.message.Message;

import static org.tiny.mq.common.protocol.ProtocolLimits.*;

/**
 * @author hch
 * @date 2026/11/9
 */
public class FileMessageStore implements MessageStore{

	private final Path messagesDir;

	private final Map<String, List<QueueLog>> topics =
		new ConcurrentHashMap<>();
	private final Map<String, List<QueueLog>> prepared = new ConcurrentHashMap<>();
	private boolean closed;

	public FileMessageStore(Path dataDir) {
		this.messagesDir = dataDir
			.toAbsolutePath()
			.normalize()
			.resolve("messages");
	}

	@Override
	public synchronized void createTopic(String topic, int queueCount) throws IOException {
		List<QueueLog> existing = topics.get(topic);
		if (existing != null) {
			ensureOpen();
			validateTopic(topic, queueCount);
			if (existing.size() != queueCount) {
				throw new IllegalArgumentException("Topic 已存在，队列数量不一致：" + topic);
			}
			return;
		}
		prepareTopic(topic, queueCount);
		publishTopic(topic);
	}

	@Override
	public synchronized void prepareTopic(String topic, int queueCount) throws IOException {
		openTopic(topic, queueCount, false);
	}

	@Override
	public synchronized void recoverTopic(String topic, int queueCount) throws IOException {
		openTopic(topic, queueCount, true);
	}

	private void openTopic(String topic, int queueCount, boolean recovering) throws IOException {
		ensureOpen();
		validateTopic(topic, queueCount);
		if (topics.containsKey(topic) || prepared.containsKey(topic)) {
			throw new IllegalStateException("Topic 已经打开：" + topic);
		}
		Path topicDir = messagesDir.resolve(directoryName(topic));
		List<QueueLog> opened = new ArrayList<>(queueCount);
		try {
			for (int queueId = 0; queueId < queueCount; queueId++) {
				Path queueFile = topicDir.resolve(queueId + ".log");
				opened.add(recovering ? QueueLog.recover(topic, queueFile)
					: QueueLog.create(topic, queueFile));
			}
			(recovering ? topics : prepared).put(topic, List.copyOf(opened));
		} catch (IOException | RuntimeException | Error failure) {
			for (QueueLog queue : opened) {
				try {
					queue.close();
				} catch (IOException closeFailure) {
					failure.addSuppressed(closeFailure);
				}
			}
			throw failure;
		}

	}

	@Override
	public synchronized void publishTopic(String topic) {
		ensureOpen();
		List<QueueLog> queues = prepared.remove(topic);
		if (queues == null) {
			throw new IllegalStateException("Topic 尚未准备：" + topic);
		}
		topics.put(topic, queues);
	}

	@Override
	public long append(String topic, int queueId, Message message) throws IOException {
		return getQueue(topic, queueId).append(message);
	}

	@Override
	public List<Message> read(String topic, int queueId, int offset, int maxCount) throws IOException {
		return getQueue(topic, queueId).read(offset, maxCount);
	}

	@Override
	public long getMaxOffset(String topic, int queueId) throws IOException {
		return getQueue(topic, queueId).getMaxOffset();
	}

	private synchronized QueueLog getQueue(String topic, int queueId) {
		ensureOpen();

		List<QueueLog> queues = topics.get(topic);
		if (queues == null) {
			throw new TopicNotFoundException("Topic 不存在：" + topic);
		}
		if (queueId < 0 || queueId >= queues.size()) {
			throw new IllegalArgumentException("队列不存在：" + queueId);
		}
		return queues.get(queueId);
	}

	@Override
	public synchronized void close() throws IOException {
		if (closed) {
			return;
		}
		closed = true;
		IOException failure = null;
		List<List<QueueLog>> allQueues = new ArrayList<>(topics.values());
		allQueues.addAll(prepared.values());
		for (List<QueueLog> queues : allQueues) {
			for (QueueLog queue : queues) {
				try {
					queue.close();
				} catch (IOException e) {
					if (failure == null) {
						failure = new IOException("关闭消息存储失败");
					}

					failure.addSuppressed(e);
				}
			}
		}
		if (failure != null) {
			throw failure;
		}
	}

	private void ensureOpen() {
		if (closed) {
			throw new IllegalStateException("消息存储已关闭");
		}
	}

	private static void validateTopic(String topic, int queueCount) {
		if (topic == null || topic.isBlank()) {
			throw new IllegalArgumentException("Topic 名称不能为空");
		}

		if (queueCount <= 0 || queueCount > MAX_QUEUE_COUNT) {
			throw new IllegalArgumentException("queueCount 超出允许范围");
		}
	}

	private static String directoryName(String topic) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest(topic.getBytes(StandardCharsets.UTF_8));

			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("当前环境不支持 SHA-256", e);
		}
	}

}
