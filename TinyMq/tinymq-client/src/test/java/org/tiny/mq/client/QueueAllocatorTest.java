package org.tiny.mq.client;

import java.util.List;
import org.junit.Test;
import org.tiny.mq.client.consumer.QueueAllocator;
import org.tiny.mq.client.selector.MessageQueue;
import static org.junit.Assert.assertEquals;

public class QueueAllocatorTest {
    private final QueueAllocator allocator = new QueueAllocator();
    private final List<MessageQueue> queues = List.of(
        new MessageQueue("orders", "broker-a", "localhost:9876", 0),
        new MessageQueue("orders", "broker-b", "localhost:9877", 0),
        new MessageQueue("orders", "broker-c", "localhost:9878", 0));

    @Test public void distributesQueuesByListPositionAcrossBrokers() {
        assertEquals(queues, allocator.allocate(queues, List.of("A"), "A"));
        List<String> members = List.of("A", "B");
        assertEquals(List.of(queues.get(0), queues.get(2)), allocator.allocate(queues, members, "A"));
        assertEquals(List.of(queues.get(1)), allocator.allocate(queues, members, "B"));
    }

    @Test public void idleAndMissingMembersReceiveNoQueues() {
        assertEquals(List.of(), allocator.allocate(queues, List.of("A", "B", "C", "D"), "D"));
        assertEquals(List.of(), allocator.allocate(queues, List.of("A"), "B"));
        assertEquals(List.of(), allocator.allocate(queues, List.of(), "A"));
    }
}
