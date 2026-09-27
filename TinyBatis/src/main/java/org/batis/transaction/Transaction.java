package org.batis.transaction;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * @author hch
 * @date 2026/9/27
 */
public interface Transaction {

	Connection getConnection() throws SQLException;

	void commit() throws SQLException;

	void rollback() throws SQLException;

	void close() throws SQLException;

	Integer getTimeout() throws SQLException;

}
