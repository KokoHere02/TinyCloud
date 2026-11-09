package org.tiny.mq.broker.store;


import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

import org.tiny.mq.broker.manager.TopicMetadata;
import org.tiny.mq.broker.manager.TopicMetadataSnapshot;
import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

import static org.tiny.mq.common.protocol.ProtocolLimits.MAX_QUEUE_COUNT;

/**
 * @author hch
 * @date 2026/11/9
 */
public class FileTopicMetadataStore implements TopicMetadataStore {

	private static final int CURRENT_VERSION = 1;

	private final Path dataDir;
	private final Path metadataFile;

	public FileTopicMetadataStore(Path dataDir) {
		this.dataDir = dataDir.toAbsolutePath().normalize();
		this.metadataFile = this.dataDir.resolve("topics.json");
	}

	@Override
	public List<TopicMetadata> load() throws IOException {
		byte[] bytes;
		try {
			bytes = Files.readAllBytes(metadataFile);
		} catch (NoSuchFileException e) {
			return Collections.emptyList();
		}
		TopicMetadataSnapshot decode;
		try {
			decode = JsonCodec.decode(bytes, TopicMetadataSnapshot.class);
		} catch (JacksonException e) {
			throw new IOException("无法解析 Topic 元数据：" + metadataFile, e);
		}
		if (decode == null || decode.version() != CURRENT_VERSION || decode.topics() == null) {
			throw new IOException("无效的版本或数据为空");
		}
		Set<String> names = new HashSet<>();
		for (TopicMetadata topic : decode.topics()) {
			if (topic == null || topic.name() == null || topic.name().isBlank()
				|| topic.queueCount() <= 0 || topic.queueCount() > MAX_QUEUE_COUNT
				|| !names.add(topic.name())) {
				throw new IOException("Topic 元数据不合法或名称重复");
			}
		}
		return List.copyOf(decode.topics());
	}

	@Override
	public void save(List<TopicMetadata> topics) throws IOException {
		TopicMetadataSnapshot snapshot =
			new TopicMetadataSnapshot(CURRENT_VERSION, List.copyOf(topics));

		// 先序列化，避免序列化失败时留下临时文件。
		byte[] content = JsonCodec.encode(snapshot);
		Files.createDirectories(dataDir);
		Path tempFile = Files.createTempFile(dataDir, "topics-", ".tmp");
		try {
			writeAndForce(tempFile, content);
			replaceAtomically(tempFile);
		} catch (IOException | RuntimeException | Error failure) {
			try {
				Files.deleteIfExists(tempFile);

			} catch (IOException cleanupFailure) {
				failure.addSuppressed(cleanupFailure);
			}
			throw failure;
		}
	}
	private void writeAndForce(Path file, byte[] content) throws IOException {
		try (FileChannel channel = FileChannel.open(
			file,
			StandardOpenOption.WRITE,
			StandardOpenOption.TRUNCATE_EXISTING
		)) {
			ByteBuffer buffer = ByteBuffer.wrap(content);

			while (buffer.hasRemaining()) {
				channel.write(buffer);
			}

			channel.force(true);
		}
	}

	private void replaceAtomically(Path tempFile) throws IOException {
		try {
			Files.move(
				tempFile,
				metadataFile,
				StandardCopyOption.ATOMIC_MOVE,
				StandardCopyOption.REPLACE_EXISTING
			);
		} catch (AtomicMoveNotSupportedException e) {
			throw new IOException(
				"当前文件系统不支持原子更新 Topic 元数据：" + metadataFile,
				e
			);
		}
	}

}
