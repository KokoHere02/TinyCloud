package org.springframework.jdbc.datasource;

import java.sql.Connection;

/**
 * @author hch
 * @date 2026/10/9
 */
public class SimpleConnectionHandle implements ConnectionHandle {

	private final Connection connection;

	public SimpleConnectionHandle(Connection connection) {
		this.connection = connection;
	}

	@Override
	public Connection getConnection() {
		return this.connection;
	}

	@Override
	public String toString() {
		return "SimpleConnectionHandle: " + this.connection;
	}


}