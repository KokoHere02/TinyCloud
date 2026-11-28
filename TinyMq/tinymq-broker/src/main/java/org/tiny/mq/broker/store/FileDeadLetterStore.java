package org.tiny.mq.broker.store;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.tiny.mq.common.message.Message;
import org.tiny.mq.remoting.codec.JsonCodec;

/** 每个来源位点保存为一条独立的死信，文件名用于跨 Broker 重启去重。 */
public final class FileDeadLetterStore {
	private static final Pattern CURSOR_PATTERN = Pattern.compile("[0-9a-f]{64}");
	private static final Pattern RECORD_FILENAME = Pattern.compile("[0-9a-f]{64}\\.json");

	private final Path directory;

	public record Key(String group, String topic, int queueId, long offset) {}
	public record DeadLetter(Key source, Message message, int attempts, String failure) {}
	public record ListedDeadLetter(String cursor, Key source, int attempts, String failure) {}
	public record DeadLetterPage(List<ListedDeadLetter> entries, boolean hasMore) {}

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

	public DeadLetterPage listDeadLetters(String group, String cursor, int limit) throws IOException {
		if (group == null || group.isBlank()) throw new IllegalArgumentException("group 不能为空");
		if (cursor != null && !CURSOR_PATTERN.matcher(cursor).matches()) {
			throw new IllegalArgumentException("cursor 必须是 64 位小写十六进制字符串");
		}
		if (limit <= 0) throw new IllegalArgumentException("limit 必须大于 0");

		Path groupDir = groupDirectory(group);
		String afterFile = cursor == null ? "" : cursor + ".json";
		List<String> files;
		try (Stream<Path> paths = Files.list(groupDir)) {
			files = paths.map(path -> path.getFileName().toString())
				.filter(name -> RECORD_FILENAME.matcher(name).matches() && name.compareTo(afterFile) > 0)
				.filter(name -> Files.isRegularFile(groupDir.resolve(name), LinkOption.NOFOLLOW_LINKS))
				.sorted()
				.limit((long) limit + 1)
				.toList();
		} catch (NoSuchFileException e) {
			return new DeadLetterPage(List.of(), false);
		} catch (UncheckedIOException e) {
			throw e.getCause();
		}

		// 多取一个文件名用于判断是否还有下一页，只读取本页选中的 JSON。
		int pageSize = Math.min(limit, files.size());
		List<ListedDeadLetter> entries = new ArrayList<>(pageSize);
		for (String name : files.subList(0, pageSize)) {
			DeadLetter letter = read(groupDir.resolve(name));
			String entryCursor = name.substring(0, name.length() - ".json".length());
			entries.add(new ListedDeadLetter(entryCursor, letter.source(), letter.attempts(), letter.failure()));
		}
		return new DeadLetterPage(List.copyOf(entries), files.size() > limit);
	}

	public Optional<DeadLetter> find(Key key) throws IOException {
		try {
			return Optional.of(read(file(key)));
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
		return groupDirectory(key.group()).resolve(digest(key) + ".json");
	}

	private Path groupDirectory(String group) {
		return directory.resolve(digest(group));
	}

	private DeadLetter read(Path path) throws IOException {
		return JsonCodec.decode(Files.readAllBytes(path), DeadLetter.class);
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
