package org.tiny.mq.client;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.handler.BrokerHandler;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.DefaultMessageStore;
import org.tiny.mq.broker.store.FileDeadLetterStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.client.consumer.Consumer;
import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.client.product.Producer;
import org.tiny.mq.remoting.transport.RemotingServer;

import static org.junit.Assert.*;

public class AutomaticConsumerIntegrationTest {
    @ClassRule public static TemporaryFolder directory = new TemporaryFolder();
    private static DefaultMessageStore store;
    private static FileDeadLetterStore deadLetters;
    private static RemotingServer server;
    private static BrokerClient sharedClient;
    private static Producer producer;

    @BeforeClass public static void connectBroker() throws Exception {
        store = new DefaultMessageStore();
        TopicManager manager = new TopicManager(store,
            new FileTopicMetadataStore(directory.getRoot().toPath()));
        manager.load();
        deadLetters = new FileDeadLetterStore(directory.getRoot().toPath());
        BrokerProcessor processor = new BrokerProcessor(store, new InMemoryConsumerOffsetStore(), manager,
            () -> {}, deadLetters);
        server = new RemotingServer(0, () -> new BrokerHandler(processor));
        try {
            server.start();
            sharedClient = new BrokerClient("127.0.0.1", server.getLocalPort(), 5000);
            sharedClient.start();
            producer = new Producer(sharedClient);
            producer.connect();
        } catch (Exception e) {
            if (sharedClient != null) sharedClient.close();
            server.close();
            store.close();
            throw e;
        }
    }

    @AfterClass public static void closeBroker() throws Exception {
        try { if (sharedClient != null) sharedClient.close(); }
        finally {
            try { if (server != null) server.close(); }
            finally { if (store != null) store.close(); }
        }
    }

    @Test public void subscriptionsAutomaticallyReceiveAndCommitIndependently() throws Exception {
        producer.createTopic("auto-orders", 1);
        producer.createTopic("auto-payments", 1);
        CountDownLatch received = new CountDownLatch(2);
        List<String> messages = new CopyOnWriteArrayList<>();
        try (Consumer consumer = new Consumer("multi-group", sharedClient)) {
            consumer.subscribe("auto-orders", 0, 10, message -> {
                messages.add(message.getTopic() + ":" + text(message.getBody()));
                received.countDown();
            });
            consumer.subscribe("auto-payments", 0, 10, message -> {
                messages.add(message.getTopic() + ":" + text(message.getBody()));
                received.countDown();
            });
            consumer.connect();
            producer.send("auto-orders", 0, bytes("order"));
            producer.send("auto-payments", 0, bytes("payment"));
            assertTrue("listeners did not receive both messages", received.await(10, TimeUnit.SECONDS));
            awaitOffset(consumer, "auto-orders", 1);
            awaitOffset(consumer, "auto-payments", 1);
            assertEquals(2, messages.size());
            assertTrue(messages.contains("auto-orders:order"));
            assertTrue(messages.contains("auto-payments:payment"));
        }
    }

    @Test public void failedMessageIsRetriedBeforeLaterMessageAndCommit() throws Exception {
        producer.createTopic("auto-retry", 1);
        producer.send("auto-retry", 0, bytes("first"));
        producer.send("auto-retry", 0, bytes("second"));
        AtomicInteger firstAttempts = new AtomicInteger();
        CountDownLatch retryStarted = new CountDownLatch(1);
        CountDownLatch allowRetry = new CountDownLatch(1);
        CountDownLatch secondHandled = new CountDownLatch(1);
        List<String> handled = new CopyOnWriteArrayList<>();
        try (Consumer consumer = new Consumer("retry-group", sharedClient)) {
            consumer.subscribe("auto-retry", 0, 10, message -> {
                String body = text(message.getBody());
                handled.add(body);
                if (body.equals("first")) {
                    if (firstAttempts.incrementAndGet() == 1) throw new Exception("expected first failure");
                    retryStarted.countDown();
                    if (!allowRetry.await(10, TimeUnit.SECONDS)) throw new Exception("retry gate timed out");
                } else {
                    secondHandled.countDown();
                }
            });
            consumer.connect();
            try {
                assertTrue("first message was not retried", retryStarted.await(10, TimeUnit.SECONDS));
                assertEquals(0L, consumer.queryOffset("auto-retry", 0).getNextOffset());
                assertEquals(List.of("first", "first"), handled);
                assertEquals(1L, secondHandled.getCount());
            } finally {
                allowRetry.countDown();
            }
            assertTrue("second message not processed after retry", secondHandled.await(10, TimeUnit.SECONDS));
            awaitOffset(consumer, "auto-retry", 2);
            assertEquals(List.of("first", "first", "second"), handled);
        }
    }

    @Test public void exhaustedMessageGoesToDeadLettersBeforeConsumingNextMessage() throws Exception {
        String topic = "auto-dead-letter";
        String group = "dead-letter-group";
        producer.createTopic(topic, 1);
        producer.send(topic, 0, bytes("bad"));
        producer.send(topic, 0, bytes("good"));
        List<String> handled = new CopyOnWriteArrayList<>();
        try (Consumer consumer = new Consumer(group, sharedClient)) {
            consumer.setMaxAttempts(3);
            consumer.subscribe(topic, 0, 10, message -> {
                String body = text(message.getBody());
                handled.add(body);
                if (body.equals("bad")) throw new IllegalStateException("expected failure");
            });
            consumer.connect();
            awaitOffset(consumer, topic, 2);
            assertEquals(List.of("bad", "bad", "bad", "good"), handled);

            var key = new FileDeadLetterStore.Key(group, topic, 0, 0);
            var deadLetter = deadLetters.find(key).orElseThrow();
            assertEquals(key, deadLetter.source());
            assertEquals(3, deadLetter.attempts());
            assertTrue(deadLetter.failure().contains("expected failure"));
            assertArrayEquals(bytes("bad"), deadLetter.message().getBody());
        }
    }

    @Test public void closeStopsListenerAndNewConsumerResumesAtCommittedOffset() throws Exception {
        producer.createTopic("auto-resume", 1);
        List<String> oldMessages = new CopyOnWriteArrayList<>();
        CountDownLatch first = new CountDownLatch(1);
        try (Consumer consumer = new Consumer("resume-group", sharedClient)) {
            consumer.subscribe("auto-resume", 0, 10, message -> {
                oldMessages.add(text(message.getBody()));
                first.countDown();
            });
            consumer.connect();
            producer.send("auto-resume", 0, bytes("first"));
            assertTrue(first.await(10, TimeUnit.SECONDS));
            awaitOffset(consumer, "auto-resume", 1);
        }
        producer.send("auto-resume", 0, bytes("second"));
        List<String> resumedMessages = new CopyOnWriteArrayList<>();
        CountDownLatch resumed = new CountDownLatch(1);
        try (Consumer consumer = new Consumer("resume-group", sharedClient)) {
            consumer.subscribe("auto-resume", 0, 10, message -> {
                resumedMessages.add(text(message.getBody()));
                resumed.countDown();
            });
            consumer.connect();
            assertTrue(resumed.await(10, TimeUnit.SECONDS));
            awaitOffset(consumer, "auto-resume", 2);
        }
        assertEquals(List.of("first"), oldMessages);
        assertEquals(List.of("second"), resumedMessages);
    }

    @Test public void validatesLifecycleAndRejectsCloseFromListener() throws Exception {
        producer.createTopic("auto-lifecycle", 1);
        CountDownLatch handled = new CountDownLatch(1);
        AtomicReference<Exception> closeError = new AtomicReference<>();
        Consumer consumer = new Consumer("lifecycle-group", sharedClient);
        try (consumer) {
            consumer.subscribe("auto-lifecycle", 0, 10, message -> {
                try { consumer.close(); }
                catch (Exception e) { closeError.set(e); }
                handled.countDown();
            });
            assertThrows(IllegalArgumentException.class,
                () -> consumer.subscribe("auto-lifecycle", 0, 1, message -> { }));
            consumer.connect();
            assertThrows(IllegalStateException.class, consumer::connect);
            assertThrows(IllegalStateException.class,
                () -> consumer.subscribe("another", 0, 1, message -> { }));
            producer.send("auto-lifecycle", 0, bytes("message"));
            assertTrue(handled.await(10, TimeUnit.SECONDS));
            assertTrue(closeError.get() instanceof IllegalStateException);
            awaitOffset(consumer, "auto-lifecycle", 1);
        }
        assertThrows(IllegalStateException.class, consumer::connect);
        assertThrows(IllegalStateException.class,
            () -> consumer.subscribe("after-close", 0, 1, message -> { }));
    }

    private static void awaitOffset(Consumer consumer, String topic, long expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        long offset;
        do {
            offset = consumer.queryOffset(topic, 0).getNextOffset();
            if (offset == expected) return;
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        } while (System.nanoTime() < deadline);
        assertEquals("offset did not reach expected value", expected, offset);
    }

    private static byte[] bytes(String value) { return value.getBytes(StandardCharsets.UTF_8); }
    private static String text(byte[] value) { return new String(value, StandardCharsets.UTF_8); }
}
