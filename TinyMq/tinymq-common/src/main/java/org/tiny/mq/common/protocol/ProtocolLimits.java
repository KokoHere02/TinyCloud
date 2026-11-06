package org.tiny.mq.common.protocol;

/**
 * @author hch
 * @date 2026/11/5
 */
public class ProtocolLimits {

	public static final int MAX_FRAME_BYTES = 64 * 1024;

	public static final int MAX_MESSAGE_BODY_BYTES = 8 * 1024;

	public static final int MAX_PULL_COUNT = 100;

	public static final int MAX_QUEUE_COUNT = 20;

	private ProtocolLimits() {
	}

}