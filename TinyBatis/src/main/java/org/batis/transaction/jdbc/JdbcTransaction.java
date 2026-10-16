package org.batis.transaction.jdbc;

import org.batis.exception.PersistenceException;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.batis.transaction.Transaction;

/**
 * @author hch
 * @date 2026/9/27
 */
public class JdbcTransaction implements Transaction {

	protected Connection connection;
	protected DataSource dataSource;
	protected boolean autoCommit;

	public JdbcTransaction(DataSource dataSource) {
		this(dataSource, false);
	}

	public JdbcTransaction(DataSource dataSource, boolean desiredAutoCommit) {
		this.dataSource = dataSource;
		this.autoCommit = desiredAutoCommit;
	}

	public JdbcTransaction(Connection connection) {
		this.connection = connection;
	}

	@Override
	public Connection getConnection() throws SQLException {
		if (connection == null) {
			openConnection();
		}
		return connection;
	}

	@Override
	public void commit() throws SQLException {
		if (connection != null && !connection.getAutoCommit()) {
			connection.commit();
		}
	}

	@Override
	public void rollback() throws SQLException {
		if (connection != null && !connection.getAutoCommit()) {
			connection.rollback();
		}
	}

	@Override
	public void close() throws SQLException {
		if (connection != null) {
			connection.close();
		}
	}

	@Override
	public Integer getTimeout() throws SQLException {
		return null;
	}

	protected void openConnection() throws SQLException {
		connection = dataSource.getConnection();
		setDesiredAutoCommit(autoCommit);
	}

	protected void setDesiredAutoCommit(boolean desiredAutoCommit) {
		try {
			if (connection.getAutoCommit() != desiredAutoCommit) {
				connection.setAutoCommit(desiredAutoCommit);
			}
		} catch (SQLException e) {
			throw new PersistenceException(
				"Error configuring AutoCommit.  " + "Your driver may not support getAutoCommit() or setAutoCommit(). "
					+ "Requested setting: " + desiredAutoCommit + ".  Cause: " + e,
				e);
		}
	}

}
