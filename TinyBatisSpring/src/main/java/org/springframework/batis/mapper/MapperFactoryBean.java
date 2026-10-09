package org.springframework.batis.mapper;

import org.batis.session.Configuration;
import org.batis.session.SqlSessionFactory;

import org.springframework.batis.logging.Logger;
import org.springframework.batis.logging.LoggerFactory;
import org.springframework.batis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * @author hch
 * @date 2026/10/9
 */
public class MapperFactoryBean<T> implements FactoryBean<T>, InitializingBean {
	private static final Logger LOGGER = LoggerFactory.getLogger(MapperFactoryBean.class);

	private Class<T> mapperInterface;
	private SqlSessionFactory sqlSessionFactory;
	private SqlSessionTemplate sqlSessionTemplate;

	public MapperFactoryBean() {
	}

	public MapperFactoryBean(Class<T> mapperInterface) {
		this.mapperInterface = mapperInterface;
	}

	public void registerMapper() {
		if (mapperInterface == null || sqlSessionFactory == null) {
			return;
		}
		Configuration configuration = sqlSessionFactory.getConfiguration();
		if (configuration.hasMapper(mapperInterface)) {
			return;
		}
		try {
			configuration.addMapper(mapperInterface);
		} catch (Exception e) {
			LOGGER.error(() -> "Error while adding the mapper '" + this.mapperInterface + "' to configuration.", e);
			throw new IllegalArgumentException(e);
		}
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		registerMapper();
	}

	@Override
	public T getObject() throws Exception {
		return sqlSessionTemplate.getMapper(mapperInterface);
	}

	@Override
	public boolean isSingleton() {
		return true;
	}

	@Override
	public Class<?> getObjectType() {
		return mapperInterface;
	}

	public void setMapperInterface(Class<T> mapperInterface) {
		this.mapperInterface = mapperInterface;
	}

	public void setSqlSessionFactory(SqlSessionFactory sqlSessionFactory) {
		this.sqlSessionFactory = sqlSessionFactory;
		this.sqlSessionTemplate = new SqlSessionTemplate(sqlSessionFactory);
	}


}