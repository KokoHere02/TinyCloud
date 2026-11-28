package org.tiny.mq.common.protocol;

/**
 * @author hch
 * @date 2026/11/3
 */
public final  class RequestCode {
	public static final int CREATE_TOPIC = 1;
	public static final int SEND_MESSAGE = 2;
	public static final int PULL_MESSAGE = 3;

	public static final int QUERY_CONSUMER_OFFSET = 4;
	public static final int COMMIT_CONSUMER_OFFSET = 5;

	public static final int REGISTER_BROKER = 6;
	public static final int BROKER_HEARTBEAT = 7;
	public static final int UNREGISTER_BROKER = 8;
	public static final int QUERY_TOPIC_ROUTE = 9;

	public static final int CONSUMER_HEARTBEAT = 10;
	public static final int REGISTER_CONSUMER = 11;
	public static final int UNREGISTER_CONSUMER = 12;
	public static final int QUERY_CONSUMER_IDS = 13;

	public static final int MOVE_TO_DLQ = 14;
	public static final int QUERY_DLQ = 15;
	public static final int GET_DEAD_LETTER = 16;


}
