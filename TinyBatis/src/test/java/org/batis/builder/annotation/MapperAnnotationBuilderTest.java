package org.batis.builder.annotation;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.batis.annotations.Param;
import org.batis.annotations.Select;
import org.batis.entity.User;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class MapperAnnotationBuilderTest {

	public interface AnnotatedUserMapper {
		// H2 使用带引号的别名，确保结果列标签与 User 字段大小写一致。
		@Select("SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = #{id}")
		User selectOne(@Param("id") Long id);

		@Select({
			"SELECT id AS \"id\", name AS \"name\", age AS \"age\"",
			"FROM users",
			"ORDER BY id"
		})
		List<User> findAll();

		@Select({
			"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users",
			"WHERE age >= #{minAge} AND name LIKE #{pattern} ORDER BY id"
		})
		List<User> findByCondition(@Param("pattern") String pattern, @Param("minAge") Integer minAge);

		@Select({
			"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users",
			"WHERE name = #{name} AND age >= #{age} ORDER BY id"
		})
		List<User> findByBean(User condition);
	}

	private Connection connection;
	private AnnotatedUserMapper mapper;
	private SqlSession sqlSession;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:annotation_mapper_" + UUID.randomUUID());
		// 初始化连接保持打开，查询期间内存数据库持续存在。
		connection = dataSource.getConnection();
		try (Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20), (2, 'Bob', 25)");
		}

		Configuration configuration = new Configuration();
		configuration.setDataSource(dataSource);
		// 只注册接口，由注解解析器自动创建 MappedStatement。
		configuration.addMapper(AnnotatedUserMapper.class);
		sqlSession = new DefaultSqlSessionFactory(configuration).openSession();
		mapper = sqlSession.getMapper(AnnotatedUserMapper.class);
	}

	@After
	public void tearDown() throws Exception {
		try {
			if (sqlSession != null) {
				sqlSession.close();
			}
		} finally {
			if (connection != null) {
				connection.close();
			}
		}
	}

	@Test
	public void testSingleStringAnnotationSelectsOneUser() {
		assertUser(mapper.selectOne(1L), 1L, "Alice", 20);
		assertUser(mapper.selectOne(2L), 2L, "Bob", 25);
		assertNull(mapper.selectOne(999L));
	}

	@Test
	public void testSqlFragmentsAndListElementMapping() throws Exception {
		// SQL 数组必须拼成有效 SQL，List<User> 必须按 User 映射每一行。
		List<User> users = mapper.findAll();
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);
		assertNotSame(users.get(0), users.get(1));

		try (Statement statement = connection.createStatement()) {
			assertEquals(2, statement.executeUpdate("DELETE FROM users"));
		}
		sqlSession.clearLocalCache();
		assertTrue(mapper.findAll().isEmpty());
	}

	@Test
	public void testAnnotatedParametersBindInSqlOrder() {
		// 方法参数先 pattern 后 minAge，SQL 占位符顺序相反。
		List<User> users = mapper.findByCondition("%", 20);
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);

		users = mapper.findByCondition("Alice", 20);
		assertEquals(1, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertTrue(mapper.findByCondition("Alice", 21).isEmpty());
	}

	@Test
	public void testBeanParameterWithSelectAnnotation() {
		User condition = new User();
		condition.setName("Bob");
		condition.setAge(20);
		List<User> users = mapper.findByBean(condition);
		assertEquals(1, users.size());
		assertUser(users.get(0), 2L, "Bob", 25);

		condition.setAge(26);
		assertTrue(mapper.findByBean(condition).isEmpty());
	}

	private static void assertUser(User user, Long id, String name, Integer age) {
		assertNotNull(user);
		assertEquals(id, user.getId());
		assertEquals(name, user.getName());
		assertEquals(age, user.getAge());
	}
}
