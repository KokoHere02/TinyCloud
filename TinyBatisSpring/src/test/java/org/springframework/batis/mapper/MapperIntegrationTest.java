package org.springframework.batis.mapper;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Map;

import org.batis.session.SqlSessionFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.spring.SqlSessionFactoryBean;
import org.springframework.batis.testfixture.MapperFixtures.MarkedAnnotation;
import org.springframework.batis.testfixture.MapperFixtures.MarkedClass;
import org.springframework.batis.testfixture.MapperFixtures.TestDataSource;
import org.springframework.batis.testfixture.MapperFixtures.UnmarkedMapper;
import org.springframework.batis.testfixture.MapperFixtures.UserMapper;
import org.springframework.batis.testfixture.MapperFixtures.UserService;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.ClassPathXmlApplicationContext;

import static org.junit.Assert.*;

public class MapperIntegrationTest {

	private ClassPathXmlApplicationContext context;
	private Connection keeper;

	@Before
	public void startContextAndDatabase() throws Exception {
		context = new ClassPathXmlApplicationContext("classpath:mapper-integration.xml");
		keeper = context.getBean("dataSource", TestDataSource.class).getConnection();
		try (Statement statement = keeper.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(30))");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice'), (2, 'Bob')");
		}
	}

	@After
	public void closeContextAndConnections() throws Exception {
		try {
			if (context != null) {
				context.close();
			}
		} finally {
			if (keeper != null) {
				keeper.close();
			}
		}
	}

	@Test
	public void xmlStartupScansMapperAndInjectsQueryableProxyIntoService() {
		UserService service = context.getBean(UserService.class);
		UserMapper mapper = context.getBean(UserMapper.class);
		assertTrue(Proxy.isProxyClass(mapper.getClass()));
		assertSame(mapper, service.getMapper());
		assertEquals("Alice", service.findName(1));
		assertEquals("Bob", service.findName(2));
		assertNull(service.findName(999));
	}

	@Test
	public void factoryAndProductLookupsPreserveTypesAndSingletonIdentity() throws Exception {
		SqlSessionFactory sessionFactory = context.getBean(SqlSessionFactory.class);
		SqlSessionFactoryBean factoryBean = context.getBean("&sqlSessionFactory", SqlSessionFactoryBean.class);
		assertSame(sessionFactory, factoryBean.getObject());
		assertSame(context.getBean("dataSource"), sessionFactory.getConfiguration().getDataSource());
		assertTrue(sessionFactory.getConfiguration().hasMapper(UserMapper.class));
		MapperFactoryBean<?> mapperFactory = context.getBean("&" + UserMapper.class.getName(), MapperFactoryBean.class);
		assertEquals(UserMapper.class, mapperFactory.getObjectType());
		UserMapper mapper = context.getBean(UserMapper.class);
		assertSame(mapper, context.getBean(UserMapper.class.getName()));
		Map<String, UserMapper> mappers = context.getBeansOfType(UserMapper.class);
		assertEquals(1, mappers.size());
		assertSame(mapper, mappers.get(UserMapper.class.getName()));
		mapperFactory.afterPropertiesSet();
		assertEquals("Alice", mapper.findName(1));
	}

	@Test
	public void repeatedScanWithSameFactoryPreservesOriginalDefinition() {
		DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
		ClassPathMapperScanner scanner = new ClassPathMapperScanner(registry, "customFactory");
		scanner.doScan("org.springframework.batis.testfixture");
		BeanDefinition original = registry.getBeanDefinition(UserMapper.class.getName());
		scanner.doScan("org.springframework.batis.testfixture", "org.springframework.batis.testfixture");
		assertSame(original, registry.getBeanDefinition(UserMapper.class.getName()));
		assertEquals(1, registry.getBeanDefinitionsName().length);
		assertNull(registry.getSingleton(UserMapper.class.getName(), false));
	}

	@Test
	public void scanningSameMapperWithDifferentFactoryRejectsWithoutOverwriting() {
		DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
		new ClassPathMapperScanner(registry, "firstFactory").doScan("org.springframework.batis.testfixture");
		BeanDefinition original = registry.getBeanDefinition(UserMapper.class.getName());
		BeansException error = assertThrows(BeansException.class,
			() -> new ClassPathMapperScanner(registry, "secondFactory").doScan("org.springframework.batis.testfixture"));
		assertTrue(error.getMessage().contains(UserMapper.class.getName()));
		assertTrue(error.getMessage().contains("secondFactory"));
		assertSame(original, registry.getBeanDefinition(UserMapper.class.getName()));
	}

	@Test
	public void scannerRejectsExistingOrdinaryBeanWithSameName() {
		DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
		BeanDefinition original = new BeanDefinition(UserService.class);
		registry.registerBeanDefinition(UserMapper.class.getName(), original);
		assertThrows(BeansException.class,
			() -> new ClassPathMapperScanner(registry, "sqlSessionFactory").doScan("org.springframework.batis.testfixture"));
		assertSame(original, registry.getBeanDefinition(UserMapper.class.getName()));
	}

	@Test
	public void scannerRegistersDefinitionsWithoutInstantiatingFactoriesAndFiltersCandidates() {
		DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
		new ClassPathMapperScanner(registry, "sqlSessionFactory").doScan("org.springframework.batis.testfixture");
		assertEquals(1, registry.getBeanDefinitionsName().length);
		BeanDefinition definition = registry.getBeanDefinition(UserMapper.class.getName());
		assertEquals(MapperFactoryBean.class, definition.getBeanClass());
		assertNull(registry.getSingleton(UserMapper.class.getName(), false));
		Object mapperInterface = null;
		Object sessionFactoryReference = null;
		for (PropertyValue property : definition.getPropertyValues().getPropertyValueList()) {
			if ("mapperInterface".equals(property.getName())) {
				mapperInterface = property.getValue();
			} else if ("sqlSessionFactory".equals(property.getName())) {
				sessionFactoryReference = property.getValue();
			}
		}
		assertSame(UserMapper.class, mapperInterface);
		assertTrue(sessionFactoryReference instanceof BeanReference);
		assertEquals("sqlSessionFactory", ((BeanReference) sessionFactoryReference).getBeanName());
		for (Class<?> excluded : new Class<?>[]{UnmarkedMapper.class, MarkedClass.class, MarkedAnnotation.class}) {
			assertFalse(registry.containsBeanDefinition(excluded.getName()));
			assertFalse(context.containsBean(excluded.getName()));
		}
	}
}
