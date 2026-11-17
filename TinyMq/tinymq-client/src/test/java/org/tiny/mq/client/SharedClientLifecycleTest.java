package org.tiny.mq.client;

import org.junit.Test;
import org.tiny.mq.client.consumer.Consumer;
import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.client.product.Producer;

import static org.junit.Assert.assertEquals;

public class SharedClientLifecycleTest {
    @Test
    public void injectedClientIsManagedByCaller() throws Exception {
        class TrackingClient extends BrokerClient {
            int starts;
            int closes;
            TrackingClient() { super("127.0.0.1", 1, 1000); }
            @Override public void start() { starts++; }
            @Override public void close() { closes++; }
        }
        TrackingClient shared = new TrackingClient();
        Producer producer = new Producer(shared);
        Consumer consumer = new Consumer("group", shared);
        producer.connect();
        consumer.connect();
        producer.close();
        consumer.close();
        assertEquals(0, shared.starts);
        assertEquals(0, shared.closes);
        shared.start();
        shared.close();
        assertEquals(1, shared.starts);
        assertEquals(1, shared.closes);
    }
}
