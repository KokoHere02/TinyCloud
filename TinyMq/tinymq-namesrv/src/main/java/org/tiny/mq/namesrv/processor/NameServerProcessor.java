package org.tiny.mq.namesrv.processor;

import java.io.IOException;
import java.util.List;

import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.BrokerHeartbeatRequest;
import org.tiny.mq.common.protocol.request.ConsumerHeartbeatRequest;
import org.tiny.mq.common.protocol.request.QueryConsumerIdsRequest;
import org.tiny.mq.common.protocol.request.RegisterConsumerRequest;
import org.tiny.mq.common.protocol.request.UnregisterConsumerRequest;
import org.tiny.mq.common.protocol.request.QueryTopicRouteRequest;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.UnRegisterBrokerRequest;
import org.tiny.mq.common.protocol.response.BrokerRouteInfo;
import org.tiny.mq.common.protocol.response.QueryConsumerIdsResponse;
import org.tiny.mq.common.protocol.response.QueryTopicRouteResponse;
import org.tiny.mq.namesrv.route.RouteManager;
import org.tiny.mq.namesrv.route.BrokerInstanceConflictException;
import org.tiny.mq.namesrv.route.BrokerNotRegisteredException;
import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

/**
 * @author hch
 * @date 2026/11/13
 */
public class NameServerProcessor {

	private final RouteManager routeManager;

	public NameServerProcessor(RouteManager routeManager) {
		this.routeManager = routeManager;
	}

	public RemotingCommand process(RemotingCommand request) {
		if (request == null) throw new IllegalArgumentException("请求不能为空");
		try {
			if (request.getCode() == null) throw new IllegalArgumentException("请求类型不能为空");
			return switch (request.getCode()) {
				case RequestCode.REGISTER_BROKER -> registerBroker(request);
				case RequestCode.BROKER_HEARTBEAT ->
					heartbeat(request);

				case RequestCode.UNREGISTER_BROKER ->
					unregisterBroker(request);

				case RequestCode.QUERY_TOPIC_ROUTE ->
					queryTopicRoute(request);
				case RequestCode.REGISTER_CONSUMER -> registerConsumer(request);
				case RequestCode.CONSUMER_HEARTBEAT -> consumerHeartbeat(request);
				case RequestCode.UNREGISTER_CONSUMER -> unregisterConsumer(request);
				case RequestCode.QUERY_CONSUMER_IDS -> queryConsumerIds(request);
				default ->
					error(request, ResponseCode.INVALID_REQUEST, "未知请求类型");
			};
		} catch (BrokerNotRegisteredException e) {
			return error(request, ResponseCode.BROKER_NOT_REGISTERED, e.getMessage());
		} catch (BrokerInstanceConflictException e) {
			return error(request, ResponseCode.BROKER_INSTANCE_CONFLICT, e.getMessage());
		} catch (IllegalArgumentException e) {
			return error(request, ResponseCode.INVALID_REQUEST, e.getMessage());
		} catch (Exception e) {
			return error(request, ResponseCode.SYSTEM_ERROR, e.getMessage());
		}

	}

	private RemotingCommand registerConsumer(RemotingCommand request) {
		RegisterConsumerRequest data = decodeBody(request, RegisterConsumerRequest.class);
		routeManager.registerConsumer(data.group(), data.consumerId(), data.topics());
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}

	private RemotingCommand consumerHeartbeat(RemotingCommand request) {
		ConsumerHeartbeatRequest data = decodeBody(request, ConsumerHeartbeatRequest.class);
		if (!routeManager.consumerHeartbeat(data.group(), data.consumerId()))
			return error(request, ResponseCode.CONSUMER_NOT_REGISTERED, "Consumer 尚未注册或已过期");
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}

	private RemotingCommand unregisterConsumer(RemotingCommand request) {
		UnregisterConsumerRequest data = decodeBody(request, UnregisterConsumerRequest.class);
		routeManager.unregisterConsumer(data.group(), data.consumerId());
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}

	private RemotingCommand queryConsumerIds(RemotingCommand request) {
		QueryConsumerIdsRequest data = decodeBody(request, QueryConsumerIdsRequest.class);
		List<String> ids = routeManager.queryConsumerIds(data.group(), data.topic());
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), JsonCodec.encode(new QueryConsumerIdsResponse(ids)));
	}

	private RemotingCommand queryTopicRoute(RemotingCommand request) {
		QueryTopicRouteRequest data = decodeBody(request, QueryTopicRouteRequest.class);
		List<BrokerRouteInfo> brokerRouteInfos = routeManager.queryTopicRoute(data.getTopic());
		QueryTopicRouteResponse routeResponse = new QueryTopicRouteResponse();
		routeResponse.setTopic(data.getTopic());
		routeResponse.setBrokers(brokerRouteInfos);
		byte[] body = JsonCodec.encode(routeResponse);
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), body);
	}

	private RemotingCommand unregisterBroker(RemotingCommand request) {
		UnRegisterBrokerRequest data = decodeBody(request, UnRegisterBrokerRequest.class);
		routeManager.unregisterBroker(data.getBrokerName(), data.getBrokerInstanceId());
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}

	private RemotingCommand heartbeat(RemotingCommand request) {
		BrokerHeartbeatRequest data = decodeBody(request, BrokerHeartbeatRequest.class);
		routeManager.heartbeat(data.getBrokerName(), data.getBrokerInstanceId());
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}

	private RemotingCommand registerBroker(RemotingCommand request) {
		RegisterBrokerRequest data = decodeBody(request, RegisterBrokerRequest.class);
		routeManager.registerBroker(data);
		return new RemotingCommand(ResponseCode.SUCCESS, request.getRequestId(), null);
	}

	private <T> T decodeBody(RemotingCommand request, Class<T> type) {
		if (request.getBody() == null || request.getBody().length == 0)
			throw new IllegalArgumentException("请求体不能为空");
		try {
			T data = JsonCodec.decode(request.getBody(), type);
			if (data == null) throw new IllegalArgumentException("请求体不能为 null");
			return data;
		} catch (JacksonException | IOException e) {
			throw new IllegalArgumentException("请求体格式不合法", e);
		}
	}

	private RemotingCommand error(RemotingCommand request, int code, String message) {
		byte[] encode = JsonCodec.encode(message);
		return new RemotingCommand(code, request.getRequestId(), encode);
	}

}
