package org.tiny.mq.broker.store;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

import org.tiny.mq.common.message.Message;
import org.tiny.mq.remoting.codec.JsonCodec;

/** 每个来源位点保存为一条独立的死信，文件名用于跨 Broker 重启去重。 */
public final class FileDeadLetterStore {

	private final Path directory;

	public record Key(String group, String topic, int queueId, long offset) {}
	public record DeadLetter(Key source, Message message, int attempts, String failure) {}

	public FileDeadLetterStore(Path dataDir) {
		directory = dataDir.toAbsolutePath().normalize().resolve("dead-letters");
	}

	public boolean contains(Key key) throws IOException {
		try {
			if (!Files.readAttributes(file(key), BasicFileAttributes.class).isRegularFile()) {
				throw new IOException("死信记录路径不是普通文件：" + key);
			}
			return true;
		} catch (NoSuchFileException e) {
			return false;
		}
	}

	public Optional<DeadLetter> find(Key key) throws IOException {
		try {
			return Optional.of(JsonCodec.decode(Files.readAllBytes(file(key)), DeadLetter.class));
		} catch (NoSuchFileException e) {
			return Optional.empty();
		}
	}

	public synchronized void putIfAbsent(DeadLetter deadLetter) throws IOException {
		if (contains(deadLetter.source())) return;
		Path target = file(deadLetter.source());
		byte[] bytes = JsonCodec.encode(deadLetter);
		Files.createDirectories(target.getParent());
		Path temp = Files.createTempFile(target.getParent(), "dead-letter-", ".tmp");
		try {
			try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
				ByteBuffer buffer = ByteBuffer.wrap(bytes);
				while (buffer.hasRemaining()) channel.write(buffer);
				channel.force(true);
			}
			Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException | RuntimeException | Error failure) {
			try { Files.deleteIfExists(temp); } catch (IOException cleanup) { failure.addSuppressed(cleanup); }
			throw failure;
		}
	}

	private Path file(Key key) {
		return directory.resolve(digest(key.group())).resolve(digest(key) + ".json");
	}

	private static String digest(Object value) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(JsonCodec.encode(value));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("当前环境不支持 SHA-256", e);
		}
	}
}
