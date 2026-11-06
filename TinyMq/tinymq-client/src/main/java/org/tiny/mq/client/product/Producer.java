package org.tiny.mq.client.product;

import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.request.CreateTopicRequest;
import org.tiny.mq.common.protocol.request.SendMessageRequest;
import org.tiny.mq.common.protocol.response.SendMessageResponse;
import org.tiny.mq.remoting.codec.JsonCodec;

/**
 * @author hch
 * @date 2026/11/6
 */
public class Producer implements AutoCloseable {

	private final BrokerClient client;
	private final boolean ownsClient;

	public Producer(String host, int port, long timeoutMillis) {
		this.client = new BrokerClient(host, port, timeoutMillis);
		this.ownsClient = true;
	}

	/** 使用外部管理的连接；调用方负责启动和关闭该连接。 */
	public Producer(BrokerClient client) {
		this.client = java.util.Objects.requireNonNull(client, "client");
		this.ownsClient = false;
	}

	public void start() throws Exception {
		if (ownsClient) {
			client.start();
		}
	}

	public long send(String topic, int queueId, byte[] body) throws Exception {
		SendMessageRequest request = new SendMessageRequest();
		request.setTopic(topic);
		request.setBody(body);
		request.setQueueId(queueId);
		RemotingCommand requested = client.request(RequestCode.SEND_MESSAGE, request);
		SendMessageResponse response = JsonCodec.decode(requested.getBody(), SendMessageResponse.class);
		return response.getOffset();
	}

	public void createTopic(
		String topic,
		int queueCount
	) throws Exception {
		CreateTopicRequest request = new CreateTopicRequest();
		request.setTopic(topic);
		request.setQueueCount(queueCount);
		client.request(RequestCode.CREATE_TOPIC, request);
	}

	@Override
	public void close() throws Exception {
		if (ownsClient) {
			client.close();
		}
	}

}
