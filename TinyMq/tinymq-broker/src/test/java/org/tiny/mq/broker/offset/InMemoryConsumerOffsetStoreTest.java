package org.tiny.mq.broker.offset;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class InMemoryConsumerOffsetStoreTest {
    @Test
    public void offsetsAreIsolatedByGroupTopicAndQueue() throws Exception {
        ConsumerOffsetStore store = new InMemoryConsumerOffsetStore();
        assertEquals(0L, store.queryOffset("group-a", "topic-a", 0));

        store.commitOffset("group-a", "topic-a", 0, 5);
        assertEquals(5L, store.queryOffset("group-a", "topic-a", 0));
        assertEquals(0L, store.queryOffset("group-b", "topic-a", 0));
        assertEquals(0L, store.queryOffset("group-a", "topic-b", 0));
        assertEquals(0L, store.queryOffset("group-a", "topic-a", 1));
    }

    @Test
    public void committedOffsetDoesNotMoveBackwards() throws Exception {
        ConsumerOffsetStore store = new InMemoryConsumerOffsetStore();
        store.commitOffset("group", "topic", 0, 5);
        store.commitOffset("group", "topic", 0, 3);
        assertEquals(5L, store.queryOffset("group", "topic", 0));
        store.commitOffset("group", "topic", 0, 8);
        assertEquals(8L, store.queryOffset("group", "topic", 0));
    }

    @Test
    public void negativeOffsetIsRejectedWithoutChangingStoredOffset() throws Exception {
        ConsumerOffsetStore store = new InMemoryConsumerOffsetStore();
        store.commitOffset("group", "topic", 0, 2);
        try {
            store.commitOffset("group", "topic", 0, -1);
            fail("negative offset must be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(2L, store.queryOffset("group", "topic", 0));
        }
    }
}
