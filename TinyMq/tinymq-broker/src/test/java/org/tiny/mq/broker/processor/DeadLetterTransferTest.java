package org.tiny.mq.broker.processor;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.FileConsumerOffsetStore;
import org.tiny.mq.broker.offset.InMemoryConsumerOffsetStore;
import org.tiny.mq.broker.store.FileDeadLetterStore;
import org.tiny.mq.broker.store.FileMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.common.message.Message;
import org.tiny.mq.common.protocol.ProtocolLimits;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.MoveToDlqRequest;
import org.tiny.mq.common.protocol.request.QueryConsumerOffsetRequest;
import org.tiny.mq.common.protocol.request.QueryDeadLetterRequest;
import org.tiny.mq.common.protocol.response.QueryConsumerOffsetResponse;
import org.tiny.mq.common.protocol.response.QueryDeadLetterResponse;
import org.tiny.mq.remoting.codec.JsonCodec;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DeadLetterTransferTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void failedDeadLetterWriteLeavesOffsetAtOriginalMessage() throws Exception {
        Path data = folder.getRoot().toPath();
        Path blockedStorage = Files.createFile(data.resolve("blocked"));
        var offsets = new InMemoryConsumerOffsetStore();
        try (var messages = new FileMessageStore(data)) {
            var manager = new TopicManager(messages, new FileTopicMetadataStore(data));
            manager.load();
            manager.createTopic("orders", 1);
            messages.append("orders", 0, new Message("orders", new byte[]{1}));
            var broker = new BrokerProcessor(messages, offsets, manager, () -> {},
                new FileDeadLetterStore(blockedStorage));

            assertEquals(ResponseCode.INTERNAL_ERROR, broker.process(moveRequest("failure")).getCode().intValue());
            assertEquals(0L, offsets.queryOffset("workers", "orders", 0));
        }
    }

    @Test public void recoversOffsetWhenBrokerStoppedAfterPersistingDeadLetter() throws Exception {
        Path data = folder.getRoot().toPath();
        var key = new FileDeadLetterStore.Key("workers", "orders", 0, 0);
        try (var messages = new FileMessageStore(data)) {
            var manager = new TopicManager(messages, new FileTopicMetadataStore(data));
            manager.load();
            manager.createTopic("orders", 1);
            var message = new Message("orders", new byte[]{1});
            messages.append("orders", 0, message);
            // 模拟死信已经落盘，Broker 在提交位点前退出。
            new FileDeadLetterStore(data).putIfAbsent(new FileDeadLetterStore.DeadLetter(key, message, 3, "original"));
        }

        try (var messages = new FileMessageStore(data)) {
            var manager = new TopicManager(messages, new FileTopicMetadataStore(data));
            manager.load();
            var offsets = new FileConsumerOffsetStore(data);
            var deadLetters = new FileDeadLetterStore(data);
            var broker = new BrokerProcessor(messages, offsets, manager, () -> {}, deadLetters);
            var query = new QueryConsumerOffsetRequest("workers", "orders", 0);
            var response = broker.process(new RemotingCommand(RequestCode.QUERY_CONSUMER_OFFSET, 1L,
                JsonCodec.encode(query)));

            assertEquals(ResponseCode.SUCCESS, response.getCode().intValue());
            assertEquals(1L, JsonCodec.decode(response.getBody(), QueryConsumerOffsetResponse.class).getNextOffset());
            assertEquals(ResponseCode.SUCCESS, broker.process(moveRequest("duplicate")).getCode().intValue());
            assertEquals("original", deadLetters.find(key).orElseThrow().failure());
            assertEquals(1L, new FileConsumerOffsetStore(data).queryOffset("workers", "orders", 0));
        }
    }

    @Test public void responseFrameLimitKeepsCursorAtLastReturnedDeadLetter() throws Exception {
        Path data = folder.getRoot().toPath();
        String topic = "t".repeat(30_000);
        var deadLetters = new FileDeadLetterStore(data);
        for (long offset = 0; offset < 2; offset++) {
            var key = new FileDeadLetterStore.Key("workers", topic, 0, offset);
            var message = new Message(topic, new byte[]{1});
            deadLetters.putIfAbsent(new FileDeadLetterStore.DeadLetter(key, message, 3, "failure"));
        }

        try (var messages = new FileMessageStore(data)) {
            var manager = new TopicManager(messages, new FileTopicMetadataStore(data));
            manager.load();
            var broker = new BrokerProcessor(messages, new InMemoryConsumerOffsetStore(), manager,
                () -> {}, deadLetters);
            var query = new QueryDeadLetterRequest();
            query.setGroup("workers");
            var first = queryDeadLetters(broker, query);
            assertEquals(1, first.getItems().size());
            assertNotNull(first.getNextCursor());

            query.setCursor(first.getNextCursor());
            var second = queryDeadLetters(broker, query);
            assertEquals(1, second.getItems().size());
            assertNotEquals(first.getItems().getFirst().offset(), second.getItems().getFirst().offset());
            assertNull(second.getNextCursor());
        }
    }

    private static QueryDeadLetterResponse queryDeadLetters(BrokerProcessor broker, QueryDeadLetterRequest query)
            throws Exception {
        var response = broker.process(new RemotingCommand(RequestCode.QUERY_DLQ, 3L, JsonCodec.encode(query)));
        assertEquals(ResponseCode.SUCCESS, response.getCode().intValue());
        assertTrue(JsonCodec.encode(response).length <= ProtocolLimits.MAX_FRAME_BYTES);
        return JsonCodec.decode(response.getBody(), QueryDeadLetterResponse.class);
    }

    private static RemotingCommand moveRequest(String failure) {
        var request = new MoveToDlqRequest("workers", "orders", 0, 0L, 3, failure);
        return new RemotingCommand(RequestCode.MOVE_TO_DLQ, 2L, JsonCodec.encode(request));
    }
}
