package org.tiny.mq.common.protocol.response;

import java.util.List;

/**
 * @author hch
 * @date 2026/11/28
 */
public class QueryDeadLetterResponse {

	private List<DeadLetterSummary> items;
	private String nextCursor;

	public QueryDeadLetterResponse() {
	}

	public QueryDeadLetterResponse(List<DeadLetterSummary> items, String nextCursor) {
		this.items = List.copyOf(items);
		this.nextCursor = nextCursor;
	}

	public List<DeadLetterSummary> getItems() {
		return items;
	}

	public String getNextCursor() {
		return nextCursor;
	}

	public record DeadLetterSummary(String topic, int queueId, long offset, int attempts, String failure) {}
}
