package org.tiny.mq.client.consumer;

import org.tiny.mq.client.internal.BrokerClient;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.request.CommitConsumerOffsetRequest;
import org.tiny.mq.common.protocol.request.PullMessageRequest;
import org.tiny.mq.common.protocol.request.QueryConsumerOffsetRequest;
import org.tiny.mq.common.protocol.response.PullMessageResponse;
import org.tiny.mq.common.protocol.response.QueryConsumerOffsetResponse;
import org.tiny.mq.remoting.codec.JsonCodec;

/**
 * @author hch
 * @date 2026/11/6
 */
public class Consumer implements AutoCloseable{

	private final String group;
	private final BrokerClient client;
	private final boolean ownsClient;

	/** 使用外部管理的连接；调用方负责启动和关闭该连接。 */
	public Consumer(String group, BrokerClient client) {
		this.group = group;
		this.client = java.util.Objects.requireNonNull(client, "client");
		this.ownsClient = false;
	}

	public Consumer(String host, int port, String group, long timeoutMillis) {
		this.group = group;
		this.client = new BrokerClient(host, port, timeoutMillis);
		this.ownsClient = true;
	}

	public void start() throws Exception {
		if (ownsClient) {
			client.start();
		}
	}

	public PullMessageResponse pull(
		String topic,
		int queueId,
		long offset,
		int maxCount
	) throws Exception {
		PullMessageRequest request = new PullMessageRequest();
		request.setOffset(offset);
		request.setMaxCount(maxCount);
		request.setTopic(topic);
		request.setQueueId(queueId);
		RemotingCommand response = client.request(RequestCode.PULL_MESSAGE, request);
		return JsonCodec.decode(response.getBody(), PullMessageResponse.class);
	}

	public void commitOffset(
		String topic,
		int queueId,
		long nextOffset
	) throws Exception {
		CommitConsumerOffsetRequest commitRequest = new CommitConsumerOffsetRequest();
		commitRequest.setGroup(group);
		commitRequest.setTopic(topic);
		commitRequest.setQueueId(queueId);
		commitRequest.setNextOffset(nextOffset);
		client.request(RequestCode.COMMIT_CONSUMER_OFFSET, commitRequest);
	}

	public QueryConsumerOffsetResponse queryOffset(
		String topic,
		Integer queueId
	) throws Exception {
		QueryConsumerOffsetRequest request = new QueryConsumerOffsetRequest(group, topic, queueId);
		RemotingCommand response = client.request(RequestCode.QUERY_CONSUMER_OFFSET, request);
		return JsonCodec.decode(response.getBody(), QueryConsumerOffsetResponse.class);
	}

	@Override
	public void close() throws Exception {
		if (ownsClient) {
			client.close();
		}
	}

}
