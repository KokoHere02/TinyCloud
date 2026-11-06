package org.tiny.mq.remoting.codec;

import java.io.IOException;

import tools.jackson.databind.ObjectMapper;

/**
 * @author hch
 * @date 2026/11/4
 */
public final class JsonCodec {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private JsonCodec() {
	}

	public static byte[] encode(Object value) {
		return MAPPER.writeValueAsBytes(value);
	}

	public static <T> T decode(byte[] bytes, Class<T> type) throws IOException {
		return MAPPER.readValue(bytes, type);
	}
}