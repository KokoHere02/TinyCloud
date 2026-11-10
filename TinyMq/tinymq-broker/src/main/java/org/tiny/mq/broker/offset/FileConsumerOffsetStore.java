package org.tiny.mq.broker.offset;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

/** 每次位点前进时同步保存完整快照。 */
public final class FileConsumerOffsetStore implements ConsumerOffsetStore {
    private static final int VERSION = 1;
    private final Path file;
    private final Map<ConsumerQueueKey, Long> offsets = new HashMap<>();

    public record Entry(String group, String topic, Integer queueId, Long nextOffset) { }
    public record Snapshot(Integer version, List<Entry> offsets) { }

    public FileConsumerOffsetStore(Path dataDir) throws IOException {
        file = dataDir.toAbsolutePath().normalize().resolve("consumer-offsets.json");
        load();
    }

    private void load() throws IOException {
        byte[] bytes;
        try { bytes = Files.readAllBytes(file); }
        catch (NoSuchFileException e) { return; }
        Snapshot snapshot;
        try { snapshot = JsonCodec.decode(bytes, Snapshot.class); }
        catch (JacksonException e) { throw new IOException("消费位点文件格式错误: " + file, e); }
        if (snapshot == null || snapshot.version() == null || snapshot.version() != VERSION || snapshot.offsets() == null) {
            throw new IOException("消费位点版本或数据无效: " + file);
        }
        for (Entry entry : snapshot.offsets()) {
            if (entry == null || entry.group() == null || entry.group().isBlank()
                || entry.topic() == null || entry.topic().isBlank()
                || entry.queueId() == null || entry.queueId() < 0
                || entry.nextOffset() == null || entry.nextOffset() < 0) {
                throw new IOException("消费位点记录无效: " + file);
            }
            ConsumerQueueKey key = new ConsumerQueueKey(entry.group(), entry.topic(), entry.queueId());
            if (offsets.putIfAbsent(key, entry.nextOffset()) != null) {
                throw new IOException("消费位点重复: " + key);
            }
        }
    }

    @Override
    public synchronized long queryOffset(String group, String topic, int queueId) {
        return offsets.getOrDefault(new ConsumerQueueKey(group, topic, queueId), 0L);
    }

    @Override
    public synchronized void commitOffset(String group, String topic, int queueId, long nextOffset)
        throws IOException {
        if (group == null || group.isBlank() || topic == null || topic.isBlank()
            || queueId < 0 || nextOffset < 0) {
            throw new IllegalArgumentException("消费位点参数不合法");
        }
        ConsumerQueueKey key = new ConsumerQueueKey(group, topic, queueId);
        if (nextOffset <= offsets.getOrDefault(key, 0L)) return;
        Map<ConsumerQueueKey, Long> updated = new HashMap<>(offsets);
        updated.put(key, nextOffset);
        List<Entry> entries = new ArrayList<>();
        updated.forEach((k, value) -> entries.add(new Entry(k.group(), k.topic(), k.queueId(), value)));
        byte[] bytes = JsonCodec.encode(new Snapshot(VERSION, entries));
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "consumer-offsets-", ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            }
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException | Error e) {
            try { Files.deleteIfExists(temp); } catch (IOException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
        offsets.clear();
        offsets.putAll(updated);
    }
}
