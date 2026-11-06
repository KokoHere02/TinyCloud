package org.tiny.mq.client.exception;

import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.remoting.codec.JsonCodec;

public class BrokerException extends RuntimeException {
	private final int responseCode;

	public BrokerException(int responseCode, String message) {
		super(message);
		this.responseCode = responseCode;
	}

	public BrokerException(int responseCode, String message, Throwable cause) {
		super(message, cause);
		this.responseCode = responseCode;
	}

	public int getResponseCode() {
		return responseCode;
	}

	public static BrokerException fromResponse(RemotingCommand response) {
		int code = response.getCode();
		byte[] body = response.getBody();

		if (body == null || body.length == 0) {
			return new BrokerException(code, "Broker 返回错误，未提供错误信息");
		}

		try {
			String message = JsonCodec.decode(body, String.class);

			if (message == null || message.isBlank()) {
				message = "Broker 返回错误，未提供错误信息";
			}

			return new BrokerException(code, message);
		} catch (Exception e) {
			return new BrokerException(
				code,
				"Broker 返回错误，但错误信息无法解析",
				e
			);
		}

	}

}
