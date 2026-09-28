package org.batis.session;

import java.io.InputStream;

import org.batis.builder.xml.XMLConfigBuilder;
import org.batis.session.defaults.DefaultSqlSessionFactory;

/**
 * @author hch
 * @date 2026/9/28
 */
public class SqlSessionFactoryBuilder {

	public SqlSessionFactory build(InputStream inputStream) {
		if (inputStream == null) {
			throw new IllegalArgumentException(
				"inputStream must not be null");
		}
		Configuration configuration =
			new XMLConfigBuilder(inputStream, new Configuration()).parse();

		return build(configuration);
	}

	public SqlSessionFactory build(Configuration configuration) {
		if (configuration == null) {
			throw new IllegalArgumentException(
				"Configuration must not be null");
		}
		if (configuration.getDataSource() == null) {
			throw new IllegalArgumentException(
				"DataSource must be configured");
		}
		return new DefaultSqlSessionFactory(configuration);
	}

}