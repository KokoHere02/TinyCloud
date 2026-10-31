package org.springframework.boot.autoconfigure.batis;

import java.util.Arrays;

import javax.sql.DataSource;

import org.batis.session.SqlSessionFactory;

import org.springframework.batis.spring.SqlSessionFactoryBean;
import org.springframework.batis.spring.SqlSessionTemplate;
import org.springframework.beans.BeansException;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;

/**
 * @author hch
 * @date 2026/10/23
 */
@AutoConfiguration
@ConditionalOnClass(name = {
	"org.batis.session.SqlSessionFactory",
	"org.springframework.batis.spring.SqlSessionFactoryBean"
})
@ConditionalOnProperty(
	name = "tinybatis.enabled",
	havingValue = "true"
)
public class TinyBatisAutoConfiguration implements ApplicationContextAware {

	private ApplicationContext context;

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		this.context = applicationContext;
	}

	@Bean
	@ConditionalOnMissingBean(SqlSessionFactory.class)
	public SqlSessionFactoryBean sqlSessionFactory(DataSource dataSource) {
		SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
		factoryBean.setDataSource(dataSource);

		String locations = context.getEnvironment().getProperty("tinybatis.mapper-locations");
		if (locations != null && !locations.isBlank()) {
			Resource[] resources = Arrays.stream(locations.split(","))
				.map(String::trim)
				.filter(path -> !path.isEmpty())
				.map(context::getResource)
				.toArray(Resource[]::new);
			factoryBean.setMapperLocations(resources);
		}
		return factoryBean;
	}

	@Bean("sqlSessionTemplate")
	@ConditionalOnMissingBean(SqlSessionTemplate.class)
	public SqlSessionTemplate sqlSessionTemplate(
		SqlSessionFactory sqlSessionFactory) {

		return new SqlSessionTemplate(sqlSessionFactory);
	}

}