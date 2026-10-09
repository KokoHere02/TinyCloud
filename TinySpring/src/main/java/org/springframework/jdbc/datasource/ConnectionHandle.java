package org.springframework.jdbc.datasource;

import java.sql.Connection;

/**
 * @author hch
 * @date 2026/10/9
 */
public interface ConnectionHandle {
	
	Connection getConnection();

	default void releaseConnection(Connection con) {
	}
}
