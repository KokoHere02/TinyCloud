package org.tiny.mq.broker.offset;

import java.io.IOException;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class FileConsumerOffsetStoreTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test public void savesMonotonicOffsetsAndRestoresGroups() throws Exception {
        FileConsumerOffsetStore store = new FileConsumerOffsetStore(directory.getRoot().toPath());
        store.commitOffset("a", "t", 0, 4);
        store.commitOffset("b", "t", 0, 2);
        store.commitOffset("a", "t", 0, 1);
        store = new FileConsumerOffsetStore(directory.getRoot().toPath());
        assertEquals(4, store.queryOffset("a", "t", 0));
        assertEquals(2, store.queryOffset("b", "t", 0));
        assertEquals(0, store.queryOffset("a", "t", 1));
    }

    @Test public void malformedSnapshotStopsStartup() throws Exception {
        Files.writeString(directory.getRoot().toPath().resolve("consumer-offsets.json"), "{bad");
        try {
            new FileConsumerOffsetStore(directory.getRoot().toPath());
            fail("corrupt snapshot must not be ignored");
        } catch (IOException expected) { }
    }
}
