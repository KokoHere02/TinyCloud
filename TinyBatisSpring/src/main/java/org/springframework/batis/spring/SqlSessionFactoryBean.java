package org.springframework.batis.spring;

import java.io.IOException;
import java.io.InputStream;

import javax.sql.DataSource;

import org.batis.builder.xml.XMLConfigBuilder;
import org.batis.builder.xml.XMLMapperBuilder;
import org.batis.session.Configuration;
import org.batis.session.SqlSessionFactory;
import org.batis.session.SqlSessionFactoryBuilder;

import org.springframework.batis.logging.Logger;
import org.springframework.batis.logging.LoggerFactory;
import org.springframework.batis.transaction.SpringManagedTransactionFactory;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.Resource;

/**
 * @author hch
 * @date 2026/10/8
 */
public class SqlSessionFactoryBean implements FactoryBean<SqlSessionFactory>, InitializingBean {

	private static final Logger LOGGER = LoggerFactory.getLogger(SqlSessionFactoryBean.class);

	private final SqlSessionFactoryBuilder sqlSessionFactoryBuilder = new SqlSessionFactoryBuilder();
	private SqlSessionFactory sqlSessionFactory;
	private DataSource dataSource;
	private Configuration configuration;
	private Resource[] mapperLocations;
	private Resource configLocation;

	@Override
	public SqlSessionFactory getObject() throws Exception {
		if (sqlSessionFactory == null) {
			afterPropertiesSet();
		}
		return sqlSessionFactory;
	}

	@Override
	public boolean isSingleton() {
		return true;
	}

	@Override
	public Class<?> getObjectType() {
		return this.sqlSessionFactory == null ? SqlSessionFactory.class : this.sqlSessionFactory.getClass();
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		this.sqlSessionFactory = buildSqlSessionFactory();
	}

	protected SqlSessionFactory buildSqlSessionFactory() throws Exception {
		Configuration targetConfiguration =
			configuration != null ? configuration : new Configuration();
		targetConfiguration.setTransactionFactory(new SpringManagedTransactionFactory());
		if (configLocation != null) {
			try (InputStream input = configLocation.getInputStream()){
				new XMLConfigBuilder(input, targetConfiguration).parse();
			}
		}

		if (dataSource != null) {
			targetConfiguration.setDataSource(dataSource);
		}

		if (mapperLocations != null) {
			for (Resource mapperLocation : mapperLocations) {
				if (mapperLocation == null) {
					continue;
				}
				try (InputStream input = mapperLocation.getInputStream())  {
					XMLMapperBuilder mapperBuilder = new XMLMapperBuilder(targetConfiguration, input);
					mapperBuilder.parse();
				} catch (Exception e) {
					throw new IOException("Failed to parse mapping resource: '" + mapperLocation + "'", e);
				}
			}
		}
		return this.sqlSessionFactoryBuilder.build(targetConfiguration);
	}

	public void setMapperLocations(Resource[] mapperLocations) {
		this.mapperLocations = mapperLocations;
	}

	public void setConfigLocation(Resource configLocation) {
		this.configLocation = configLocation;
	}

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	public Resource[] getMapperLocations() {
		return mapperLocations;
	}

	public Resource getConfigLocation() {
		return configLocation;
	}

	public DataSource getDataSource() {
		return dataSource;
	}

	public void setConfiguration(Configuration configuration) {
		this.configuration = configuration;
	}

}