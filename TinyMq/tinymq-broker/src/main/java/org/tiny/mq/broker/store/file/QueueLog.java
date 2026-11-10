package org.tiny.mq.broker.store.file;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

import org.tiny.mq.common.message.Message;

/**
 * @author hch
 * @date 2026/11/9
 */
public final class QueueLog implements AutoCloseable {
	private static final Logger LOGGER = Logger.getLogger(QueueLog.class.getName());

	private final String topic;
	private final FileChannel channel;

	private final List<Long> positions = new ArrayList<>();

	private boolean failed;
	private boolean closed;

	private QueueLog(String topic, FileChannel channel) {
		this.topic = topic;
		this.channel = channel;
	}

	private static QueueLog openAndRecover(String topic, FileChannel channel) throws IOException {
		try {
			QueueLog queueLog = new QueueLog(topic, channel);
			queueLog.recover();
			return queueLog;
		} catch (IOException | RuntimeException | Error failure) {
			try {
				channel.close();
			} catch (IOException closeFailure) {
				failure.addSuppressed(closeFailure);
			}

			throw failure;
		}
	}

	public static QueueLog create(String topic, Path file) throws IOException {
		Objects.requireNonNull(topic, "topic");
		Objects.requireNonNull(file, "file");
		Files.createDirectories(file.toAbsolutePath().getParent());

		FileChannel channel = FileChannel.open(
			file,
			StandardOpenOption.CREATE_NEW,
			StandardOpenOption.READ,
			StandardOpenOption.WRITE
		);

		return openAndRecover(topic, channel);
	}

	public static QueueLog recover(String topic, Path file) throws IOException {
		Objects.requireNonNull(topic, "topic");
		Objects.requireNonNull(file, "file");
		FileChannel channel = FileChannel.open(
			file,
			StandardOpenOption.READ,
			StandardOpenOption.WRITE
		);

		return openAndRecover(topic, channel);
	}


	public synchronized long append(Message message) throws IOException {
		ensureAvailable();
		if (message == null) {
			throw new IllegalArgumentException("消息不能为空");
		}

		if (!topic.equals(message.getTopic())) {
			throw new IllegalArgumentException("消息 Topic 与队列不一致");
		}
		if (positions.size() == Integer.MAX_VALUE) {
			throw new IOException("队列消息数量已达到当前实现上限");
		}
		ByteBuffer record = MessageRecordCodec.encode(message.getBody());
		long startPosition = channel.size();
		long offset = positions.size();
		try {
			writeFully(record, startPosition);
			channel.force(true);
			positions.add(startPosition);

			return offset;
		} catch (IOException | RuntimeException failure) {
			rollbackOrMarkFailed(startPosition, failure);
			throw failure;
		}
	}

	public synchronized List<Message> read(long offset, int maxCount)
		throws IOException {

		ensureAvailable();
		if (offset < 0) {
			throw new IllegalArgumentException("offset 不能小于 0");
		}

		if (maxCount <= 0) {
			throw new IllegalArgumentException("maxCount 必须大于 0");
		}

		if (offset >= positions.size()) {
			return List.of();
		}
		int start = Math.toIntExact(offset);
		int count = Math.min(maxCount, positions.size() - start);
		List<Message> result = new ArrayList<>(count);
		long fileSize = channel.size();
		for (int i = 0; i < count; i++) {
			long position = positions.get(start + i);
			MessageRecordCodec.DecodedRecord record =
				MessageRecordCodec.read(channel, position, fileSize);
			result.add(new Message(topic, record.body()));
		}
		return result;
	}

	public synchronized long getMaxOffset() {
		ensureAvailable();
		return positions.size();
	}

	@Override
	public synchronized void close() throws IOException {
		if (closed) {
			return;
		}
		closed = true;
		channel.close();
	}

	private void recover() throws IOException {
		long fileSize = channel.size();
		long position = 0;
		while (position < fileSize) {
			if (positions.size() == Integer.MAX_VALUE) {
				throw new IOException("队列消息数量超过当前实现上限");
			}
			MessageRecordCodec.DecodedRecord record;
			try {
				record = MessageRecordCodec.read(channel, position, fileSize);
			} catch (MessageRecordCodec.IncompleteRecordException e) {
				channel.truncate(position);
				channel.force(true);
				LOGGER.warning("截断不完整的队列尾部：topic=" + topic + ", position=" + position);
				break;
			}
			positions.add(position);
			position = record.nextPosition();
		}
	}

	private void writeFully(ByteBuffer buffer, long startPosition)
		throws IOException {
		long position = startPosition;

		while (buffer.hasRemaining()) {
			int count = channel.write(buffer, position);

			if (count <= 0) {
				throw new IOException("写入消息记录时没有取得进度");
			}

			position += count;
		}
	}
	private void rollbackOrMarkFailed(
		long startPosition,
		Throwable originalFailure
	) {
		try {
			channel.truncate(startPosition);
			channel.force(true);
		} catch (IOException | RuntimeException rollbackFailure) {
			failed = true;
			originalFailure.addSuppressed(rollbackFailure);
		}
	}

	private void ensureAvailable() {
		if (closed || failed) {
			throw new IllegalStateException("消息队列已关闭或不可用");
		}
	}

}
