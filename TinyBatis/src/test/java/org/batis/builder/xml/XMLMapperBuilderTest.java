package org.batis.builder.xml;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.batis.annotations.Param;
import org.batis.entity.User;
import org.batis.mapping.SqlCommandType;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class XMLMapperBuilderTest {

	// 仅声明方法和参数名，SQL 全部来自 XML。
	public interface XmlUserMapper {
		User find(Long id);
		List<User> findAll();
		Long count();
		List<String> findNames(Integer age);
		List<String> findNamesCdata(Integer age);
		int insert(User user);
		int update(@Param("id") Long id, @Param("age") Integer age, @Param("name") String name);
		int delete(Long id);
	}

	private Connection keeper;
	private Configuration configuration;
	private SqlSessionFactory factory;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:xml_mapper_" + UUID.randomUUID());
		keeper = dataSource.getConnection();
		try (Statement statement = keeper.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20), (2, 'Bob', 25)");
		}
		configuration = new Configuration();
		configuration.setDataSource(dataSource);
		configuration.addMapper(XmlUserMapper.class);
		try (InputStream input = getClass().getResourceAsStream("/mapper/XmlUserMapper.xml")) {
			assertNotNull("Mapper XML resource is missing", input);
			new XMLMapperBuilder(configuration, input).parse();
		}
		factory = new DefaultSqlSessionFactory(configuration);
	}

	@After
	public void tearDown() throws Exception {
		if (keeper != null) {
			keeper.close();
		}
	}

	@Test
	public void testRegistersMethodIdsAndCommandTypes() {
		String namespace = XmlUserMapper.class.getName() + ".";
		assertEquals(SqlCommandType.SELECT, configuration.getMappedStatement(namespace + "find").getSqlCommandType());
		assertEquals(User.class, configuration.getMappedStatement(namespace + "find").getResultType());
		assertNotNull(configuration.getMappedStatement(namespace + "findAll"));
		assertNull(configuration.getMappedStatement(namespace + "select"));
		assertEquals(SqlCommandType.INSERT, configuration.getMappedStatement(namespace + "insert").getSqlCommandType());
		assertEquals(SqlCommandType.UPDATE, configuration.getMappedStatement(namespace + "update").getSqlCommandType());
		assertEquals(SqlCommandType.DELETE, configuration.getMappedStatement(namespace + "delete").getSqlCommandType());
		assertNull(configuration.getMappedStatement(namespace + "insert").getResultType());
		assertNull(configuration.getMappedStatement(namespace + "update").getResultType());
		assertNull(configuration.getMappedStatement(namespace + "delete").getResultType());
	}

	@Test
	public void testQueriesThroughMapperAndStatementId() {
		try (SqlSession session = factory.openSession()) {
			XmlUserMapper mapper = session.getMapper(XmlUserMapper.class);
			assertUser(mapper.find(1L), 1L, "Alice", 20);
			assertNull(mapper.find(999L));
			List<User> users = mapper.findAll();
			assertEquals(2, users.size());
			assertUser(users.get(0), 1L, "Alice", 20);
			assertUser(users.get(1), 2L, "Bob", 25);
			assertNotSame(users.get(0), users.get(1));
			assertEquals(Long.valueOf(2), mapper.count());
			assertUser(session.selectOne(XmlUserMapper.class.getName() + ".find", 2L), 2L, "Bob", 25);
		}
	}

	@Test
	public void testEscapedXmlAndCdataExecuteEquivalentSql() {
		try (SqlSession session = factory.openSession()) {
			XmlUserMapper mapper = session.getMapper(XmlUserMapper.class);
			assertEquals(Arrays.asList("Alice"), mapper.findNames(25));
			assertEquals(Arrays.asList("Alice"), mapper.findNamesCdata(25));
			assertTrue(mapper.findNames(20).isEmpty());
		}
	}

	@Test
	public void testCrudCommitIsVisibleToAnotherSession() {
		try (SqlSession session = factory.openSession()) {
			XmlUserMapper mapper = session.getMapper(XmlUserMapper.class);
			writeAll(mapper);
			assertOriginalData();
			session.commit();
		}
		try (SqlSession session = factory.openSession()) {
			XmlUserMapper mapper = session.getMapper(XmlUserMapper.class);
			assertUser(mapper.find(1L), 1L, "Changed", null);
			assertNull(mapper.find(2L));
			assertUser(mapper.find(3L), 3L, "张三", 30);
		}
	}

	@Test
	public void testCrudRollbackRestoresOriginalData() {
		try (SqlSession session = factory.openSession()) {
			writeAll(session.getMapper(XmlUserMapper.class));
			session.rollback();
		}
		assertOriginalData();
	}

	@Test
	public void testCloseRollsBackUncommittedXmlWrites() {
		try (SqlSession session = factory.openSession()) {
			writeAll(session.getMapper(XmlUserMapper.class));
		}
		assertOriginalData();
	}

	private void writeAll(XmlUserMapper mapper) {
		User user = new User();
		user.setId(3L);
		user.setName("张三");
		user.setAge(30);
		assertEquals(1, mapper.insert(user));
		assertEquals(1, mapper.update(1L, null, "Changed"));
		assertEquals(1, mapper.delete(2L));
		assertEquals(0, mapper.update(999L, 99, "Missing"));
		assertEquals(0, mapper.delete(999L));
		assertUser(mapper.find(1L), 1L, "Changed", null);
		assertNull(mapper.find(2L));
		assertUser(mapper.find(3L), 3L, "张三", 30);
	}

	private void assertOriginalData() {
		try (SqlSession session = factory.openSession()) {
			XmlUserMapper mapper = session.getMapper(XmlUserMapper.class);
			assertUser(mapper.find(1L), 1L, "Alice", 20);
			assertUser(mapper.find(2L), 2L, "Bob", 25);
			assertNull(mapper.find(3L));
		}
	}

	private static void assertUser(User user, Long id, String name, Integer age) {
		assertNotNull(user);
		assertEquals(id, user.getId());
		assertEquals(name, user.getName());
		assertEquals(age, user.getAge());
	}
}
