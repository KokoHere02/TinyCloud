package org.tiny.mq.broker.processor;

import org.tiny.mq.broker.exception.TopicNotFoundException;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.ConsumerOffsetStore;
import org.tiny.mq.broker.store.FileDeadLetterStore;
import org.tiny.mq.broker.store.FileDeadLetterStore.DeadLetter;
import org.tiny.mq.broker.store.FileDeadLetterStore.Key;
import org.tiny.mq.broker.store.MessageStore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.tiny.mq.common.protocol.request.CommitConsumerOffsetRequest;
import org.tiny.mq.common.protocol.request.CreateTopicRequest;
import org.tiny.mq.common.protocol.request.GetDeadLetterRequest;
import org.tiny.mq.common.protocol.request.MoveToDlqRequest;
import org.tiny.mq.common.message.Message;
import org.tiny.mq.common.protocol.ProtocolLimits;
import org.tiny.mq.common.protocol.request.PullMessageRequest;
import org.tiny.mq.common.protocol.request.QueryDeadLetterRequest;
import org.tiny.mq.common.protocol.response.GetDeadLetterResponse;
import org.tiny.mq.common.protocol.response.PullMessageResponse;
import org.tiny.mq.common.protocol.request.QueryConsumerOffsetRequest;
import org.tiny.mq.common.protocol.response.QueryConsumerOffsetResponse;
import org.tiny.mq.common.protocol.response.QueryDeadLetterResponse;
import org.tiny.mq.common.protocol.response.QueryDeadLetterResponse.DeadLetterSummary;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.SendMessageRequest;
import org.tiny.mq.common.protocol.response.SendMessageResponse;
import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

/**
 * @author hch
 * @date 2026/11/4
 */
public final class BrokerProcessor {
	private static final Logger LOGGER = Logger.getLogger(BrokerProcessor.class.getName());
	private static final int DEFAULT_DEAD_LETTER_PAGE_SIZE = 20;
	private static final int MAX_DEAD_LETTER_PAGE_SIZE = 50;

	private final MessageStore messageStore;
	private final ConsumerOffsetStore offsetStore;
	private final TopicManager topicManager;
	private final Runnable topicChanged;
	private final FileDeadLetterStore deadLetterStore;

	public BrokerProcessor(MessageStore messageStore, ConsumerOffsetStore offsetStore, TopicManager topicManager) {
		this(messageStore, offsetStore, topicManager, () -> {});
	}

	public BrokerProcessor(MessageStore messageStore, ConsumerOffsetStore offsetStore, TopicManager topicManager,
			Runnable topicChanged) {
		this(messageStore, offsetStore, topicManager, topicChanged, null);
	}

	public BrokerProcessor(MessageStore messageStore, ConsumerOffsetStore offsetStore, TopicManager topicManager,
			Runnable topicChanged, FileDeadLetterStore deadLetterStore) {
		this.messageStore = messageStore;
		this.offsetStore = offsetStore;
		this.topicManager = topicManager;
		this.topicChanged = java.util.Objects.requireNonNull(topicChanged, "topicChanged");
		this.deadLetterStore = deadLetterStore;
	}

	public RemotingCommand process(RemotingCommand request) {
		try {

			return switch (request.getCode()) {
				case RequestCode.CREATE_TOPIC -> createTopic(request);
				case RequestCode.SEND_MESSAGE -> sentMessage(request);
				case RequestCode.PULL_MESSAGE -> pullMessage(request);
				case RequestCode.QUERY_CONSUMER_OFFSET -> queryConsumerOffset(request);
				case RequestCode.COMMIT_CONSUMER_OFFSET -> commitConsumerOffset(request);
				case RequestCode.MOVE_TO_DLQ -> moveToDeadLetter(request);
				case RequestCode.QUERY_DLQ -> queryDeadLetter(request);
				case RequestCode.GET_DEAD_LETTER -> getDeadLetter(request);
				default -> error(request, ResponseCode.INVALID_REQUEST, "未知请求类型");
			};

		} catch (TopicNotFoundException e) {
			return error(request, ResponseCode.TOPIC_NOT_FOUND, e.getMessage());
		} catch (IllegalArgumentException e) {
			return error(request, ResponseCode.INVALID_REQUEST, e.getMessage());
		} catch (Exception e) {
			LOGGER.log(Level.SEVERE, "处理 Broker 请求失败，code=" + request.getCode(), e);
			return error(request, ResponseCode.INTERNAL_ERROR, "服务端处理失败");
		}
	}

	private RemotingCommand queryDeadLetter(RemotingCommand request) throws IOException {
		if (deadLetterStore == null) {
			return error(request, ResponseCode.INTERNAL_ERROR, "Broker 未配置死信存储");
		}
		byte[] body = request.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		QueryDeadLetterRequest data;
		try {
			data = JsonCodec.decode(body, QueryDeadLetterRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		int limit = data.getLimit() == null ? DEFAULT_DEAD_LETTER_PAGE_SIZE
			: Math.min(data.getLimit(), MAX_DEAD_LETTER_PAGE_SIZE);
		var page = deadLetterStore.listDeadLetters(data.getGroup(), data.getCursor(), limit);
		List<DeadLetterSummary> summaries = new ArrayList<>(page.entries().size());
		RemotingCommand response = deadLetterListResponse(request, summaries, null);
		for (var entry : page.entries()) {
			Key source = entry.source();
			summaries.add(new DeadLetterSummary(source.topic(), source.queueId(), source.offset(),
				entry.attempts(), entry.failure()));
			String nextCursor = summaries.size() < page.entries().size() || page.hasMore() ? entry.cursor() : null;
			RemotingCommand candidate = deadLetterListResponse(request, summaries, nextCursor);
			if (JsonCodec.encode(candidate).length > ProtocolLimits.MAX_FRAME_BYTES) {
				if (summaries.size() == 1) throw new IllegalArgumentException("单条死信摘要超过响应大小上限");
				break;
			}
			response = candidate;
		}
		return response;
	}

	private RemotingCommand deadLetterListResponse(RemotingCommand request, List<DeadLetterSummary> items,
			String nextCursor) {
		byte[] body = JsonCodec.encode(new QueryDeadLetterResponse(items, nextCursor));
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), body);
	}

	private RemotingCommand getDeadLetter(RemotingCommand request) throws IOException {
		if (deadLetterStore == null) {
			return error(request, ResponseCode.INTERNAL_ERROR, "Broker 未配置死信存储");
		}
		byte[] body = request.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		GetDeadLetterRequest data;
		try {
			data = JsonCodec.decode(body, GetDeadLetterRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null || data.group() == null || data.group().isBlank()
				|| data.topic() == null || data.topic().isBlank() || data.queueId() == null || data.queueId() < 0
				|| data.offset() == null || data.offset() < 0) {
			throw new IllegalArgumentException("死信来源参数不合法");
		}

		Key key = new Key(data.group(), data.topic(), data.queueId(), data.offset());
		var found = deadLetterStore.find(key);
		if (found.isEmpty()) {
			return error(request, ResponseCode.DEAD_LETTER_NOT_FOUND, "死信不存在");
		}
		DeadLetter letter = found.get();
		GetDeadLetterResponse payload = new GetDeadLetterResponse(letter.attempts(), letter.failure(),
			letter.message().getBody());
		RemotingCommand response = new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(),
			JsonCodec.encode(payload));
		if (JsonCodec.encode(response).length > ProtocolLimits.MAX_FRAME_BYTES) {
			throw new IllegalArgumentException("死信详情超过响应大小上限");
		}
		return response;
	}

	private RemotingCommand queryConsumerOffset(RemotingCommand remotingCommand) throws IOException {
		byte[] body = remotingCommand.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		QueryConsumerOffsetRequest data;
		try {
			data = JsonCodec.decode(body, QueryConsumerOffsetRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null || data.getTopic() == null || data.getTopic().isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		if (data.getGroup() == null || data.getGroup().isBlank()) {
			throw new IllegalArgumentException("group 不能为空");
		}
		if (data.getQueueId() == null) {
			throw new IllegalArgumentException("queueId 不能为空");
		}
		long maxOffset = messageStore.getMaxOffset(data.getTopic(), data.getQueueId());
		long nextOffset = queryOffset(data.getGroup(), data.getTopic(), data.getQueueId(), maxOffset);
		QueryConsumerOffsetResponse response = new QueryConsumerOffsetResponse(nextOffset);
		byte[] encode = JsonCodec.encode(response);
		return new RemotingCommand(ResponseCode.SUCCESS, remotingCommand.getRequestId(), encode);
	}

	private long queryOffset(String group, String topic, int queueId, long maxOffset) throws IOException {
		synchronized (offsetStore) {
			long storedOffset = offsetStore.queryOffset(group, topic, queueId);
			long nextOffset = storedOffset;
			// 死信写入后如果位点提交失败，下次查询先补交再把位点交给消费者。
			while (deadLetterStore != null && nextOffset < maxOffset
					&& deadLetterStore.contains(new Key(group, topic, queueId, nextOffset))) {
				nextOffset++;
			}
			if (nextOffset > storedOffset) offsetStore.commitOffset(group, topic, queueId, nextOffset);
			return nextOffset;
		}
	}

	private RemotingCommand commitConsumerOffset(RemotingCommand remotingCommand) throws IOException {
		byte[] body = remotingCommand.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		CommitConsumerOffsetRequest data;
		try {
			data = JsonCodec.decode(body, CommitConsumerOffsetRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null || data.getTopic() == null || data.getTopic().isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		if (data.getGroup() == null || data.getGroup().isBlank()) {
			throw new IllegalArgumentException("group 不能为空");
		}
		if (data.getQueueId() == null) {
			throw new IllegalArgumentException("queueId 不能为空");
		}
		if (data.getNextOffset() == null) {
			throw new IllegalArgumentException("nextOffset 不能为空");
		}
		if (data.getNextOffset() < 0 || data.getNextOffset() > messageStore.getMaxOffset(data.getTopic(), data.getQueueId())) {
			throw new IllegalArgumentException("nextOffset 不合法");
		}
		synchronized (offsetStore) {
			offsetStore.commitOffset(data.getGroup(), data.getTopic(), data.getQueueId(), data.getNextOffset());
		}
		return new RemotingCommand(ResponseCode.SUCCESS, remotingCommand.getRequestId(), null);
	}

	private RemotingCommand moveToDeadLetter(RemotingCommand request) throws IOException {
		if (deadLetterStore == null) {
			return error(request, ResponseCode.INTERNAL_ERROR, "Broker 未配置死信存储");
		}
		byte[] body = request.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		MoveToDlqRequest data;
		try {
			data = JsonCodec.decode(body, MoveToDlqRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null || data.group() == null || data.group().isBlank()
				|| data.topic() == null || data.topic().isBlank() || data.queueId() == null || data.queueId() < 0
				|| data.offset() == null || data.offset() < 0 || data.offset() >= Integer.MAX_VALUE
				|| data.attempts() <= 0 || data.failure() == null
				|| data.failure().length() > MoveToDlqRequest.MAX_FAILURE_LENGTH) {
			throw new IllegalArgumentException("死信转移参数不合法");
		}

		Key key = new Key(data.group(), data.topic(), data.queueId(), data.offset());
		synchronized (offsetStore) {
			long nextOffset = offsetStore.queryOffset(key.group(), key.topic(), key.queueId());
			if (nextOffset < key.offset()) {
				throw new IllegalArgumentException("只能转移当前消费位点上的消息");
			}
			if (nextOffset == key.offset()) {
				if (!deadLetterStore.contains(key)) {
					List<Message> messages = messageStore.read(key.topic(), key.queueId(), (int) key.offset(), 1);
					if (messages.isEmpty()) throw new IllegalArgumentException("原消息不存在");
					deadLetterStore.putIfAbsent(new DeadLetter(key, messages.getFirst(), data.attempts(), data.failure()));
				}
				offsetStore.commitOffset(key.group(), key.topic(), key.queueId(), key.offset() + 1);
			}
		}
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}


	private RemotingCommand createTopic(RemotingCommand remotingCommand) throws IOException {
		byte[] body = remotingCommand.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		CreateTopicRequest data;
		try {
			data = JsonCodec.decode(body, CreateTopicRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null || data.getTopic() == null || data.getTopic().isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		topicManager.createTopic(data.getTopic(), data.getQueueCount());
		topicChanged.run();
		return new RemotingCommand(ResponseCode.SUCCESS, remotingCommand.getRequestId(), null);

	}

	private RemotingCommand sentMessage(RemotingCommand remotingCommand) {
		byte[] body = remotingCommand.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}

		SendMessageRequest data;
		try {
			data = JsonCodec.decode(body, SendMessageRequest.class);
			if (data == null) {
				throw new IllegalArgumentException("json解析失败数据为空");
			}
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data.getBody() == null) {
			throw new IllegalArgumentException("消息体不能为空");
		}
		if (data.getBody().length > ProtocolLimits.MAX_MESSAGE_BODY_BYTES) {
			throw new IllegalArgumentException("消息体过大");
		}
		if (data.getTopic() == null || data.getTopic().isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		Message message = new Message(data.getTopic(), data.getBody());
		if (data.getQueueId() == null) {
			throw new IllegalArgumentException("queueId 不能为空");
		}
		long size = 0;
		try {
			size = messageStore.append(data.getTopic(), data.getQueueId() ,message);
		} catch (IOException e) {
			throw new RuntimeException("读取文件移除",e);
		}
		SendMessageResponse response = new SendMessageResponse();
		response.setOffset(size);
		byte[] encode = JsonCodec.encode(response);
		return new RemotingCommand(ResponseCode.SUCCESS, remotingCommand.getRequestId(), encode);
	}

	private RemotingCommand pullMessage(RemotingCommand remotingCommand) {
		byte[] body = remotingCommand.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}

		PullMessageRequest data;
		try {
			data = JsonCodec.decode(body, PullMessageRequest.class);
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
		if (data == null || data.getTopic() == null || data.getTopic().isBlank()) {
			throw new IllegalArgumentException("topic 不能为空");
		}
		if (data.getMaxCount() <= 0) {
			throw new IllegalArgumentException("maxCount 必须大于 0");
		}

		int count = Math.min(data.getMaxCount(), ProtocolLimits.MAX_PULL_COUNT);

		if (data.getQueueId() == null) {
			throw new IllegalArgumentException("queueId 不能为空");
		}
		List<Message> messages = null;
		try {
			messages = messageStore.read(
				data.getTopic(),
				data.getQueueId(),
				Math.toIntExact(data.getOffset()),
				count
			);
		} catch (IOException e) {
			throw new RuntimeException("读取文件异常", e);
		}
		List<Message> selected = new ArrayList<>();
		for (Message message : messages) {
			selected.add(message);

			PullMessageResponse payload = new PullMessageResponse(
				selected,
				data.getOffset() + selected.size()
			);
			RemotingCommand candidate = new RemotingCommand(
				ResponseCode.SUCCESS,
				remotingCommand.getRequestId(),
				JsonCodec.encode(payload)
			);

			if (JsonCodec.encode(candidate).length > ProtocolLimits.MAX_FRAME_BYTES) {
				selected.removeLast();
				if (selected.isEmpty()) {
					throw new IllegalArgumentException("消息体过大");
				}
				break;
			}
		}
		PullMessageResponse payload = new PullMessageResponse(
			selected,
			data.getOffset() + selected.size()
		);
		byte[] encode = JsonCodec.encode(payload);
		return new RemotingCommand(ResponseCode.SUCCESS, remotingCommand.getRequestId(), encode);
	}

	private RemotingCommand error(RemotingCommand request, int code, String message) {
		byte[] encode = JsonCodec.encode(message);
		return new RemotingCommand(code, request.getRequestId(), encode);
	}

}
