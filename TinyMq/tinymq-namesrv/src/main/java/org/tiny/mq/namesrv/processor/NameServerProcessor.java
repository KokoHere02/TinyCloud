package org.tiny.mq.namesrv.processor;

import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.namesrv.route.RouteManager;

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
		try {
			return switch (request.getCode()) {
				case RequestCode.REGISTER_BROKER -> registerBroker(request);
				case RequestCode.BROKER_HEARTBEAT ->
					heartbeat(request);

				case RequestCode.UNREGISTER_BROKER ->
					unregisterBroker(request);

				case RequestCode.QUERY_TOPIC_ROUTE ->
					queryTopicRoute(request);
				default ->
					error(request, ResponseCode.INVALID_REQUEST, "未知请求类型");
			};
		} catch (Exception e) {
		}

	}

	private RemotingCommand queryTopicRoute(RemotingCommand request) {
		return null;
	}

	private RemotingCommand unregisterBroker(RemotingCommand request) {
		return null;
	}

	private RemotingCommand heartbeat(RemotingCommand request) {
		return null;
	}

	private RemotingCommand registerBroker(RemotingCommand remotingCommand) {

	}

	private RemotingCommand error(RemotingCommand request, int code, String message) {

	}


}