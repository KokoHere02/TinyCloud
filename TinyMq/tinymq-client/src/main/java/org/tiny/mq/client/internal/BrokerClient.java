package org.tiny.mq.client.internal;

import java.util.Optional;

import org.tiny.mq.client.exception.BrokerException;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.GetDeadLetterRequest;
import org.tiny.mq.common.protocol.request.QueryDeadLetterRequest;
import org.tiny.mq.common.protocol.response.GetDeadLetterResponse;
import org.tiny.mq.common.protocol.response.QueryDeadLetterResponse;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;

/**
 * @author hch
 * @date 2026/11/6
 */
public class BrokerClient implements AutoCloseable  {

	private final RemotingClient remotingClient;
	private final long timeoutMillis;

	public BrokerClient(RemotingClient remotingClient, long timeoutMillis) {
		this.remotingClient = remotingClient;
		this.timeoutMillis = timeoutMillis;
	}

	public BrokerClient(String host, int port, long timeoutMillis) {
		this.remotingClient = new RemotingClient(host, port);
		this.timeoutMillis = timeoutMillis;
	}

	public void start() throws Exception {
		remotingClient.connect();
	}

	public RemotingCommand  request(int code, Object body) throws Exception {
		RemotingCommand response = remotingClient.invokeSync(
			code,
			JsonCodec.encode(body),
			timeoutMillis
		);

		if (response.getCode() != ResponseCode.SUCCESS) {
			// 解码 Broker 返回的错误信息，并抛出包含响应码的异常
			throw BrokerException.fromResponse(response);
		}

		return response;
	}

	/** 查询当前 Broker 的死信。cursor 为 null 时从第一页开始。 */
	public QueryDeadLetterResponse listDeadLetters(String group, String cursor, Integer limit) throws Exception {
		QueryDeadLetterRequest query = new QueryDeadLetterRequest();
		query.setGroup(group);
		query.setCursor(cursor);
		query.setLimit(limit);
		RemotingCommand response = request(RequestCode.QUERY_DLQ, query);
		return JsonCodec.decode(response.getBody(), QueryDeadLetterResponse.class);
	}

	/** 按来源定位当前 Broker 上的一条死信，并返回原消息正文。 */
	public Optional<GetDeadLetterResponse> getDeadLetter(String group, String topic, int queueId, long offset)
			throws Exception {
		var query = new GetDeadLetterRequest(group, topic, queueId, offset);
		try {
			RemotingCommand response = request(RequestCode.GET_DEAD_LETTER, query);
			return Optional.of(JsonCodec.decode(response.getBody(), GetDeadLetterResponse.class));
		} catch (BrokerException e) {
			if (e.getResponseCode() == ResponseCode.DEAD_LETTER_NOT_FOUND) return Optional.empty();
			throw e;
		}
	}

	@Override
	public void close() throws Exception {
		remotingClient.close();
	}

}
