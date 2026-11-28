package org.tiny.mq.common.protocol;

/**
 * @author hch
 * @date 2026/11/4
 */
public final class ResponseCode {

	public static final int SUCCESS = 0;

	public static final int INVALID_REQUEST = 21;
	public static final int INTERNAL_ERROR = 22;
	public static final int TOPIC_NOT_FOUND = 23;
	public static final int SERVER_BUSY = 24;
	public static final int SYSTEM_ERROR = 25;
	public static final int BROKER_NOT_REGISTERED = 26;
	public static final int BROKER_INSTANCE_CONFLICT = 27;
	public static final int CONSUMER_NOT_REGISTERED = 28;
	public static final int DEAD_LETTER_NOT_FOUND = 29;

}
