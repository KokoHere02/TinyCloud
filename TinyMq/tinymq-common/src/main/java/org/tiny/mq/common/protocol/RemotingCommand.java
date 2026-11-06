package org.tiny.mq.common.protocol;

/**
 * @author hch
 * @date 2026/11/3
 */
public class RemotingCommand {

	private Integer code;
	private Long  requestId;
	private byte[] body;

	public RemotingCommand() {
	}

	public RemotingCommand(Integer code, Long requestId, byte[] body) {
		this.code = code;
		this.requestId = requestId;
		this.body = body;
	}

	public Integer getCode() {
		return code;
	}

	public void setCode(Integer code) {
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