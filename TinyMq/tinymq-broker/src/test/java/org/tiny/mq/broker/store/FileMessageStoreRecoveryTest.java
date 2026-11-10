package org.tiny.mq.broker.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.exception.TopicNotFoundException;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.manager.TopicMetadata;
import org.tiny.mq.common.message.Message;

import static org.junit.Assert.*;

public class FileMessageStoreRecoveryTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test
    public void recoversExistingQueuesAndRejectsMissingFile() throws Exception {
        Path data = directory.getRoot().toPath();
        try (FileMessageStore store = new FileMessageStore(data)) {
            TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(data));
            manager.load();
            manager.createTopic("orders", 2);
            assertEquals(0L, store.append("orders", 1,
                new Message("orders", "hello".getBytes(StandardCharsets.UTF_8))));
        }
        try (FileMessageStore store = new FileMessageStore(data)) {
            TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(data));
            manager.load();
            assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8),
                store.read("orders", 1, 0, 1).get(0).getBody());
            assertEquals(1L, store.getMaxOffset("orders", 1));
        }
        Path queueFile;
        try (Stream<Path> paths = Files.walk(data.resolve("messages"))) {
            queueFile = paths.filter(p -> p.getFileName().toString().equals("1.log"))
                .findFirst().orElseThrow();
        }
        Files.delete(queueFile);
        try (FileMessageStore store = new FileMessageStore(data)) {
            TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(data));
            try {
                manager.load();
                fail("missing queue file must fail recovery");
            } catch (IOException expected) { }
            assertFalse(Files.exists(queueFile));
        }
    }

    @Test
    public void metadataFailureLeavesPreparedQueuesInaccessible() throws Exception {
        Path data = directory.getRoot().toPath();
        TopicMetadataStore failing = new TopicMetadataStore() {
            @Override public List<TopicMetadata> load() { return List.of(); }
            @Override public void save(List<TopicMetadata> topics) throws IOException {
                throw new IOException("simulated failure");
            }
        };
        try (FileMessageStore store = new FileMessageStore(data)) {
            TopicManager manager = new TopicManager(store, failing);
            manager.load();
            try {
                manager.createTopic("orders", 1);
                fail("metadata failure must be reported");
            } catch (IOException expected) { }
            try {
                store.append("orders", 0, new Message("orders", new byte[0]));
                fail("uncommitted topic must not be accessible");
            } catch (TopicNotFoundException expected) { }
        }
        // Residual files are preserved and must not be silently reused.
        try (FileMessageStore store = new FileMessageStore(data)) {
            try {
                store.createTopic("orders", 1);
                fail("existing queue file must not be overwritten");
            } catch (IOException expected) { }
        }
    }
}
