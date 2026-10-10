package org.springframework.batis.transaction;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.batis.transaction.Transaction;

import org.springframework.batis.logging.Logger;
import org.springframework.batis.logging.LoggerFactory;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author hch
 * @date 2026/10/10
 */
public class SpringManagedTransaction implements Transaction {

	private static final Logger LOGGER = LoggerFactory.getLogger(SpringManagedTransaction.class);
	private final DataSource dataSource;
	private Connection connection;
	private boolean autoCommit;
	private boolean isConnectionTransactional;


	public SpringManagedTransaction(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@Override
	public Connection getConnection() throws SQLException {
		if (this.connection == null) {
			openConnection();
		}
		return this.connection;
	}

	private void openConnection() throws SQLException {
		this.connection = DataSourceUtils.getConnection(this.dataSource);
		this.autoCommit = this.connection.getAutoCommit();
		this.isConnectionTransactional =
			DataSourceUtils.isConnectionTransactional(this.connection, this.dataSource);
	}

	@Override
	public void commit() throws SQLException {
		if (this.connection != null && !this.isConnectionTransactional && !this.autoCommit) {
			LOGGER.debug(() -> "Committing JDBC Connection [" + this.connection + "]");
			this.connection.commit();
		}
	}

	@Override
	public void rollback() throws SQLException {
		if (this.connection != null && !this.isConnectionTransactional && !this.autoCommit) {
			LOGGER.debug(() -> "Rolling back JDBC Connection [" + this.connection + "]");
			this.connection.rollback();
		}
	}

	@Override
	public void close() throws SQLException {
		DataSourceUtils.releaseConnection(this.connection, this.dataSource);
	}

	@Override
	public Integer getTimeout() throws SQLException {
		var holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		if (holder != null && holder.hasTimeout()) {
			return holder.getTimeToLiveInSeconds();
		}
		return null;
	}

}