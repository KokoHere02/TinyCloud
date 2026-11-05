package org.tiny.mq.common;

/**
 * @author hch
 * @date 2026/11/3
 */
public class RemotingCommand {

	private int code;
	private Long  requestId;
	private byte[] body;

	public RemotingCommand() {
	}

	public RemotingCommand(int code, Long requestId, byte[] body) {
		this.code = code;
		this.requestId = requestId;
		this.body = body;
	}

	public int getCode() {
		return code;
	}

	public void setCode(int code) {
		this.code = code;
	}

	public Long getRequestId() {
		return requestId;
	}

	public void setRequestId(Long requestId) {
		this.requestId = requestId;
	}

	public byte[] getBody() {
		return body;
	}

	public void setBody(byte[] body) {
		this.body = body;
	}

}