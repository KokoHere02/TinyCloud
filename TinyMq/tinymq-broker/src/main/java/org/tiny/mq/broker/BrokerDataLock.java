package org.tiny.mq.broker;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class BrokerDataLock implements AutoCloseable {
    private final FileChannel channel;
    private final FileLock lock;

    private BrokerDataLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    public static BrokerDataLock acquire(Path dataDir) throws IOException {
        Files.createDirectories(dataDir);
        FileChannel channel = FileChannel.open(dataDir.resolve("broker.lock"),
            StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock;
            try { lock = channel.tryLock(); }
            catch (OverlappingFileLockException e) { throw new IOException("数据目录已被使用: " + dataDir, e); }
            if (lock == null) throw new IOException("数据目录已被使用: " + dataDir);
            return new BrokerDataLock(channel, lock);
        } catch (IOException | RuntimeException | Error e) {
            try { channel.close(); } catch (IOException close) { e.addSuppressed(close); }
            throw e;
        }
    }

    @Override
    public synchronized void close() throws IOException {
        if (!channel.isOpen()) return;
        try { lock.release(); } finally { channel.close(); }
    }
}
