package org.tiny.mq.common.protocol.response;

/**
 * @author hch
 * @date 2026/11/6
 */
public class QueryConsumerOffsetResponse {

	private long nextOffset;

	public QueryConsumerOffsetResponse() {
	}

	public QueryConsumerOffsetResponse(long nextOffset) {
		this.nextOffset = nextOffset;
	}

	public long getNextOffset() {
		return nextOffset;
	}

	public void setNextOffset(long nextOffset) {
		this.nextOffset = nextOffset;
	}

}