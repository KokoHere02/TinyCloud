package org.tiny.mq.broker.store.file;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.common.message.Message;
import static org.junit.Assert.*;

public class QueueLogRecoveryTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test public void truncatesPartialTailButRejectsCorruptRecord() throws Exception {
        Path file = directory.getRoot().toPath().resolve("queue.log");
        try (QueueLog queue = QueueLog.create("t", file)) {
            queue.append(new Message("t", new byte[] {1, 2, 3}));
        }
        long completeSize = Files.size(file);
        ByteBuffer partial = MessageRecordCodec.encode(new byte[] {4, 5, 6});
        partial.limit(partial.limit() - 1);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            while (partial.hasRemaining()) channel.write(partial, completeSize + partial.position());
        }
        try (QueueLog queue = QueueLog.recover("t", file)) {
            assertEquals(1, queue.getMaxOffset());
            assertEquals(completeSize, Files.size(file));
            assertArrayEquals(new byte[] {1, 2, 3}, queue.read(0, 1).get(0).getBody());
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            channel.write(ByteBuffer.wrap(new byte[] {9}), 12);
        }
        try {
            QueueLog.recover("t", file).close();
            fail("CRC corruption must fail recovery");
        } catch (IOException expected) { }
        assertEquals(completeSize, Files.size(file));
    }

    @Test public void concurrentAppendsHaveUniqueOffsetsAndRecover() throws Exception {
        Path file = directory.getRoot().toPath().resolve("concurrent.log");
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try (QueueLog queue = QueueLog.create("t", file)) {
            List<Future<Long>> futures = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                final byte body = (byte) i;
                futures.add(executor.submit(() -> queue.append(new Message("t", new byte[] {body}))));
            }
            Set<Long> offsets = new HashSet<>();
            for (Future<Long> future : futures) offsets.add(future.get());
            assertEquals(20, offsets.size());
            for (long i = 0; i < 20; i++) assertTrue(offsets.contains(i));
        } finally { executor.shutdownNow(); }
        try (QueueLog queue = QueueLog.recover("t", file)) {
            Set<Byte> bodies = new HashSet<>();
            for (Message message : queue.read(0, 20)) bodies.add(message.getBody()[0]);
            assertEquals(20, bodies.size());
        }
    }
}
