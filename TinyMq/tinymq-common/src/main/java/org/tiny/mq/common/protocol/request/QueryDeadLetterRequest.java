package org.tiny.mq.common.protocol.request;

/**
 * @author hch
 * @date 2026/11/28
 */
public class QueryDeadLetterRequest {

	private String group;
	private String cursor;
	private Integer limit;

	public QueryDeadLetterRequest() {
	}

	public String getGroup() {
		return group;
	}

	public void setGroup(String group) {
		this.group = group;
	}

	public String getCursor() {
		return cursor;
	}

	public void setCursor(String cursor) {
		this.cursor = cursor;
	}

	public Integer getLimit() {
		return limit;
	}

	public void setLimit(Integer limit) {
		this.limit = limit;
	}

}