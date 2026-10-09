package org.batis.transaction;

import javax.sql.DataSource;

/**
 * @author hch
 * @date 2026/10/9
 */
public interface TransactionFactory {

	Transaction newTransaction(DataSource dataSource, boolean autoCommit);
}
