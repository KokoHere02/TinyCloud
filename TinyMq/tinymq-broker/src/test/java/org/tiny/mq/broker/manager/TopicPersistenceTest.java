package org.tiny.mq.broker.manager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;

import static org.junit.Assert.*;

public class TopicPersistenceTest {
    @Rule
    public TemporaryFolder directory = new TemporaryFolder();

    @Test
    public void createsAndRestoresTopicsAcrossRestart() throws Exception {
        Path dataDir = directory.getRoot().toPath();
        DefaultMessageStore firstStore = new DefaultMessageStore();
        TopicManager first = new TopicManager(firstStore, new FileTopicMetadataStore(dataDir));
        try {
            first.createTopic("early", 1);
            fail("creating before load must fail");
        } catch (IllegalStateException expected) { }
        first.load();
        first.createTopic("orders", 2);
        first.createTopic("payments", 1);

        DefaultMessageStore restoredStore = new DefaultMessageStore();
        TopicManager restored = new TopicManager(restoredStore, new FileTopicMetadataStore(dataDir));
        restored.load();
        assertEquals(0, restoredStore.getMaxOffset("orders", 1));
        assertEquals(0, restoredStore.getMaxOffset("payments", 0));
        restored.createTopic("orders", 2);
        try {
            restored.createTopic("orders", 1);
            fail("different queue count must fail");
        } catch (IllegalArgumentException expected) { }
        try {
            restored.load();
            fail("repeated load must fail");
        } catch (IllegalStateException expected) { }
    }

    @Test
    public void invalidSnapshotsFailBeforeCreatingAnyTopics() throws Exception {
        Path file = directory.getRoot().toPath().resolve("topics.json");
        String[] invalid = {
            "{broken",
            "{\"version\":2,\"topics\":[]}",
            "{\"version\":1,\"topics\":[{\"name\":\"ok\",\"queueCount\":1},{\"name\":\"ok\",\"queueCount\":1}]}",
            "{\"version\":1,\"topics\":[{\"name\":\" \" ,\"queueCount\":1}]}",
            "{\"version\":1,\"topics\":[{\"name\":\"bad\",\"queueCount\":0}]}"
        };
        for (String json : invalid) {
            Files.writeString(file, json, StandardCharsets.UTF_8);
            TopicManager manager = new TopicManager(new DefaultMessageStore(),
                new FileTopicMetadataStore(directory.getRoot().toPath()));
            try {
                manager.load();
                fail("invalid snapshot must fail: " + json);
            } catch (IOException expected) { }
            try {
                manager.createTopic("new", 1);
                fail("failed load must not allow creation");
            } catch (IllegalStateException expected) { }
            assertEquals(json, Files.readString(file, StandardCharsets.UTF_8));
        }
    }
}
