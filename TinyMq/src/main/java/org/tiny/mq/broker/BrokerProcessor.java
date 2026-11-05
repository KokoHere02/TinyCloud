package org.tiny.mq.broker;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.tiny.mq.common.CreateTopicRequest;
import org.tiny.mq.common.Message;
import org.tiny.mq.common.ProtocolLimits;
import org.tiny.mq.common.PullMessageRequest;
import org.tiny.mq.common.PullMessageResponse;
import org.tiny.mq.common.RemotingCommand;
import org.tiny.mq.common.RequestCode;
import org.tiny.mq.common.ResponseCode;
import org.tiny.mq.common.SendMessageResponse;
import org.tiny.mq.common.TopicNotFoundException;
import org.tiny.mq.utils.JsonCodec;
import tools.jackson.core.JacksonException;

/**
 * @author hch
 * @date 2026/11/4
 */
public final class BrokerProcessor {

	private final MessageStore messageStore;

	public BrokerProcessor(MessageStore messageStore) {
		this.messageStore = messageStore;
	}

	public RemotingCommand process(RemotingCommand request) {
		try {

			return switch (request.getCode()) {
				case RequestCode.CREATE_TOPIC -> createTopic(request);
				case RequestCode.SEND_MESSAGE -> sentMessage(request);
				case RequestCode.PULL_MESSAGE -> pullMessage(request);
				default -> error(request, ResponseCode.INVALID_REQUEST, "未知请求类型");
			};

		} catch (TopicNotFoundException e) {
			return error(request, ResponseCode.TOPIC_NOT_FOUND, e.getMessage());
		} catch (IllegalArgumentException e) {
			return error(request, ResponseCode.INVALID_REQUEST, e.getMessage());
		} catch (Exception e) {
			return error(request, ResponseCode.INTERNAL_ERROR, "服务端处理失败");
		}
	}

	private RemotingCommand createTopic(RemotingCommand remotingCommand) {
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
		messageStore.createTopic(data.getTopic());
		return new RemotingCommand(ResponseCode.SUCCESS, remotingCommand.getRequestId(), null);

	}

	private RemotingCommand sentMessage(RemotingCommand remotingCommand) {
		byte[] body = remotingCommand.getBody();
		if (body == null || body.length == 0) {
			throw new IllegalArgumentException("请求体不能为空");
		}
		if (body.length > ProtocolLimits.MAX_MESSAGE_BODY_BYTES) {
			throw new IllegalArgumentException("消息体过大");
		}
		Message data;
		try {
			data = JsonCodec.decode(body, Message.class);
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
		long size = messageStore.append(data);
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

		List<Message> messages = messageStore.read(
			data.getTopic(),
			Math.toIntExact(data.getOffset()),
			count
		);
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