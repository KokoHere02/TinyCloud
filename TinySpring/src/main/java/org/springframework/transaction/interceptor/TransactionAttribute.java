package org.springframework.transaction.interceptor;

import org.springframework.transaction.TransactionDefinition;

/**
 * @author hch
 * @date 2026/10/11
 */
public interface TransactionAttribute extends TransactionDefinition {

	boolean rollbackOn(Throwable ex);

}
