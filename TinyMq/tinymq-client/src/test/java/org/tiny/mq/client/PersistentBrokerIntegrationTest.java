package org.tiny.mq.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.handler.BrokerHandler;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.FileConsumerOffsetStore;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.FileMessageStore;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileDeadLetterStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.client.consumer.Consumer;
import org.tiny.mq.client.product.Producer;
import org.tiny.mq.client.exception.BrokerException;
import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.MoveToDlqRequest;
import org.tiny.mq.common.protocol.response.QueryDeadLetterResponse.DeadLetterSummary;
import org.tiny.mq.remoting.transport.RemotingServer;
import static org.junit.Assert.*;

public class PersistentBrokerIntegrationTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test public void rejectedWorkReturnsBusyResponse() throws Exception {
        DefaultMessageStore store = new DefaultMessageStore();
        TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(directory.getRoot().toPath()));
        manager.load();
        BrokerProcessor processor = new BrokerProcessor(store, new InMemoryConsumerOffsetStore(), manager);
        RemotingServer server = new RemotingServer(0, () -> new BrokerHandler(processor,
            task -> { throw new RejectedExecutionException(); }));
        try {
            server.start();
            try (Producer producer = new Producer("127.0.0.1", server.getLocalPort(), 5000)) {
                producer.connect();
                try {
                    producer.createTopic("orders", 1);
                    fail("rejected request must return busy");
                } catch (BrokerException expected) {
                    assertEquals(ResponseCode.SERVER_BUSY, expected.getResponseCode());
                }
            }
        } finally { server.close(); store.close(); }
    }

    @Test public void messagesAndCommittedOffsetSurviveBrokerRestart() throws Exception {
        Path data = directory.getRoot().toPath();
        try (TestBroker broker = new TestBroker(data);
             Producer producer = new Producer("127.0.0.1", broker.port(), 5000);
             Consumer consumer = new Consumer("127.0.0.1", broker.port(), "group", 5000)) {
            producer.connect(); consumer.connect();
            producer.createTopic("orders", 1);
            producer.send("orders", 0, "first".getBytes(StandardCharsets.UTF_8));
            producer.send("orders", 0, "second".getBytes(StandardCharsets.UTF_8));
            consumer.commitOffset("orders", 0, 1);
        }
        try (TestBroker broker = new TestBroker(data);
             Consumer consumer = new Consumer("127.0.0.1", broker.port(), "group", 5000)) {
            consumer.connect();
            long offset = consumer.queryOffset("orders", 0).getNextOffset();
            assertEquals(1, offset);
            assertArrayEquals("second".getBytes(StandardCharsets.UTF_8),
                consumer.pull("orders", 0, offset, 1).getMessages().get(0).getBody());
        }
    }

    @Test public void deadLetterPageAndDetailsSurviveBrokerRestart() throws Exception {
        Path data = directory.getRoot().toPath();
        String cursor;
        Set<Long> offsets = new HashSet<>();
        try (TestBroker broker = new TestBroker(data);
             BrokerClient client = new BrokerClient("127.0.0.1", broker.port(), 5000);
             Producer producer = new Producer(client)) {
            client.start();
            producer.connect();
            producer.createTopic("orders", 1);
            for (long offset = 0; offset < 3; offset++) {
                producer.send("orders", 0, new byte[]{(byte) offset, (byte) 0xff});
                client.request(RequestCode.MOVE_TO_DLQ,
                    new MoveToDlqRequest("workers", "orders", 0, offset, 3, "failed"));
            }
            client.request(RequestCode.MOVE_TO_DLQ,
                new MoveToDlqRequest("other-workers", "orders", 0, 0L, 2, "other failure"));

            var page = client.listDeadLetters("workers", null, 2);
            assertEquals(2, page.getItems().size());
            cursor = page.getNextCursor();
            assertNotNull(cursor);
            assertEquals(64, cursor.length());
            for (DeadLetterSummary item : page.getItems()) {
                assertEquals("orders", item.topic());
                assertEquals(0, item.queueId());
                assertEquals(3, item.attempts());
                assertEquals("failed", item.failure());
                assertTrue(offsets.add(item.offset()));
            }
            var empty = client.listDeadLetters("unknown-workers", null, null);
            assertTrue(empty.getItems().isEmpty());
            assertNull(empty.getNextCursor());
            BrokerException invalid = assertThrows(BrokerException.class,
                () -> client.listDeadLetters("workers", "invalid-cursor", 2));
            assertEquals(ResponseCode.INVALID_REQUEST, invalid.getResponseCode());
            BrokerException invalidDetail = assertThrows(BrokerException.class,
                () -> client.getDeadLetter("workers", "orders", 0, -1));
            assertEquals(ResponseCode.INVALID_REQUEST, invalidDetail.getResponseCode());
        }

        try (TestBroker broker = new TestBroker(data);
             BrokerClient client = new BrokerClient("127.0.0.1", broker.port(), 5000)) {
            client.start();
            var page = client.listDeadLetters("workers", cursor, 2);
            assertEquals(1, page.getItems().size());
            var item = page.getItems().getFirst();
            assertTrue(offsets.add(item.offset()));
            assertEquals(Set.of(0L, 1L, 2L), offsets);
            assertNull(page.getNextCursor());

            var detail = client.getDeadLetter("workers", item.topic(), item.queueId(), item.offset()).orElseThrow();
            assertEquals(3, detail.attempts());
            assertEquals("failed", detail.failure());
            assertArrayEquals(new byte[]{(byte) item.offset(), (byte) 0xff}, detail.body());

            var other = client.getDeadLetter("other-workers", "orders", 0, 0).orElseThrow();
            assertEquals("other failure", other.failure());
            assertTrue(client.getDeadLetter("other-workers", "orders", 0, 1).isEmpty());
        }
    }

    private static final class TestBroker implements AutoCloseable {
        private final FileMessageStore store;
        private final ThreadPoolExecutor workers;
        private final RemotingServer server;
        TestBroker(Path data) throws Exception {
            store = new FileMessageStore(data);
            TopicManager manager = new TopicManager(store, new FileTopicMetadataStore(data));
            manager.load();
            BrokerProcessor processor = new BrokerProcessor(store, new FileConsumerOffsetStore(data), manager,
                () -> {}, new FileDeadLetterStore(data));
            workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16));
            server = new RemotingServer(0, () -> new BrokerHandler(processor, workers));
            server.start();
        }
        int port() { return server.getLocalPort(); }
        @Override public void close() throws Exception {
            server.stopAccepting();
            workers.shutdown();
            if (!workers.awaitTermination(5, TimeUnit.SECONDS)) throw new IllegalStateException("worker timeout");
            try { server.close(); } finally { store.close(); }
        }
    }
}
