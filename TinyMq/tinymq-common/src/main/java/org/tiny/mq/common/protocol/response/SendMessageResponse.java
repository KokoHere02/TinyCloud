package org.tiny.mq.common.protocol.response;

/**
 * @author hch
 * @date 2026/11/4
 */
public class SendMessageResponse {

	private long offset;

	public long getOffset() {
		return offset;
	}

	public void setOffset(long offset) {
		this.offset = offset;
	}

}