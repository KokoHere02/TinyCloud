package org.springframework.boot.autoconfigure.batis;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @author hch
 * @date 2026/10/23
 */
@AutoConfiguration
@ConditionalOnProperty(
	name = "tinybatis.enabled",
	havingValue = "true"
)
public class DataSourceTransactionManagerAutoConfiguration {

	@Bean("transactionManager")
	@ConditionalOnMissingBean(PlatformTransactionManager.class)
	public DataSourceTransactionManager transactionManager(DataSource dataSource) {
		DataSourceTransactionManager manager = new DataSourceTransactionManager();
		manager.setDataSource(dataSource);
		return manager;
	}
}