package org.springframework.batis.mapper;

import org.batis.session.Configuration;
import org.batis.session.SqlSessionFactory;

import org.springframework.batis.logging.Logger;
import org.springframework.batis.logging.LoggerFactory;
import org.springframework.batis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.BeansException;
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

	public void setSqlSessionTemplate(SqlSessionTemplate template) {
		this.sqlSessionTemplate = template;
	}

	public MapperFactoryBean(Class<T> mapperInterface) {
		this.mapperInterface = mapperInterface;
	}

	public void registerMapper() {
		Configuration configuration = sqlSessionFactory.getConfiguration();
		if (configuration.hasMapper(mapperInterface)) {
			return;
		}
		try {
			configuration.addMapper(mapperInterface);
		} catch (Exception e) {
			LOGGER.error(() -> "Error while adding the mapper '" + this.mapperInterface + "' to configuration.", e);
			throw new BeansException("Could not register Mapper " + mapperInterface.getName(), e);
		}
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		if (mapperInterface == null) {
			throw new BeansException("Property 'mapperInterface' is required");
		}
		if (!mapperInterface.isInterface() || mapperInterface.isAnnotation()) {
			throw new BeansException(
				"Property 'mapperInterface' must be a Mapper interface: "
					+ mapperInterface.getName());
		}
		if (sqlSessionTemplate != null) {
			SqlSessionFactory templateFactory = sqlSessionTemplate.getSqlSessionFactory();
			if (templateFactory == null) {
				throw new BeansException("Property 'sqlSessionTemplate' must reference a SqlSessionFactory for Mapper "
					+ mapperInterface.getName());
			}
			if (sqlSessionFactory != null && sqlSessionFactory != templateFactory) {
				throw new BeansException("Properties 'sqlSessionFactory' and 'sqlSessionTemplate' must reference "
					+ "the same SqlSessionFactory for Mapper " + mapperInterface.getName());
			}
			this.sqlSessionFactory = templateFactory;
		} else {
			if (sqlSessionFactory == null) {
				throw new BeansException("Property 'sqlSessionFactory' or 'sqlSessionTemplate' is required for Mapper "
					+ mapperInterface.getName());
			}
			this.sqlSessionTemplate = new SqlSessionTemplate(sqlSessionFactory);
		}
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
	}

}
