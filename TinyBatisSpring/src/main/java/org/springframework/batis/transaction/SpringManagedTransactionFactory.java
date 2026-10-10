package org.springframework.batis.transaction;

import javax.sql.DataSource;

import org.batis.transaction.Transaction;
import org.batis.transaction.TransactionFactory;

/**
 * @author hch
 * @date 2026/10/9
 */
public class SpringManagedTransactionFactory implements TransactionFactory {

	@Override
	public Transaction newTransaction(DataSource dataSource, boolean autoCommit) {
		return new SpringManagedTransaction(dataSource);
	}

}