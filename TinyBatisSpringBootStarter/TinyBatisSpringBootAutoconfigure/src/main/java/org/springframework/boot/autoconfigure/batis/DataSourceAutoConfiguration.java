package org.springframework.boot.autoconfigure.batis;

import javax.sql.DataSource;

import org.batis.datasource.UnpooledDataSource;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * @author hch
 * @date 2026/10/23
 */
@AutoConfiguration
@EnableConfigurationProperties(value = DataSourceProperties.class)
@ConditionalOnProperty(name = "spring.datasource.url")
public class DataSourceAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean(DataSource.class)
	public DataSource dataSource(DataSourceProperties properties) {
		return new UnpooledDataSource(
			properties.getDriverClassName(),
			properties.getUrl(),
			properties.getUsername(),
			properties.getPassword()
		);
	}
}