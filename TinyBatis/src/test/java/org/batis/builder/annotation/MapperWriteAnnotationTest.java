package org.batis.builder.annotation;

import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import org.batis.annotations.Delete;
import org.batis.annotations.Insert;
import org.batis.annotations.Param;
import org.batis.annotations.Select;
import org.batis.annotations.Update;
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

public class MapperWriteAnnotationTest {

	public interface WriteMapper {
		@Insert({"INSERT INTO users (id, name, age)", "VALUES (#{id}, #{name}, #{age})"})
		int insert(User user);

		// 参数顺序与 SQL 中的占位符顺序不同。
		@Update({"UPDATE users SET name = #{name}, age = #{age}", "WHERE id = #{id}"})
		Integer update(@Param("id") Long id, @Param("age") Integer age, @Param("name") String name);

		@Delete("DELETE FROM users WHERE id = #{id}")
		int delete(Long id);

		@Delete("DELETE FROM users")
		int deleteAll();

		@Select("SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = #{id}")
		User find(Long id);
	}

	private Connection keeper;
	private Configuration configuration;
	private SqlSessionFactory factory;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:write_annotation_" + UUID.randomUUID());
		keeper = dataSource.getConnection();
		try (Statement statement = keeper.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20), (2, 'Bob', 25)");
		}
		configuration = new Configuration();
		configuration.setDataSource(dataSource);
		// 所有 SQL 均由注解注册，不手动创建 MappedStatement。
		configuration.addMapper(WriteMapper.class);
		factory = new DefaultSqlSessionFactory(configuration);
	}

	@After
	public void tearDown() throws Exception {
		if (keeper != null) {
			keeper.close();
		}
	}

	@Test
	public void testAnnotationsRegisterCorrectCommandTypes() {
		String namespace = WriteMapper.class.getName() + ".";
		assertEquals(SqlCommandType.INSERT, configuration.getMappedStatement(namespace + "insert").getSqlCommandType());
		assertEquals(SqlCommandType.UPDATE, configuration.getMappedStatement(namespace + "update").getSqlCommandType());
		assertEquals(SqlCommandType.DELETE, configuration.getMappedStatement(namespace + "delete").getSqlCommandType());
	}

	@Test
	public void testInsertBeanAndCommit() {
		try (SqlSession session = factory.openSession()) {
			WriteMapper mapper = session.getMapper(WriteMapper.class);
			assertEquals(1, mapper.insert(user(3L, "O'Reilly", null)));
			assertUser(mapper.find(3L), 3L, "O'Reilly", null);
			assertNull(readCommitted(3L));
			session.commit();
		}
		assertUser(readCommitted(3L), 3L, "O'Reilly", null);
	}

	@Test
	public void testUpdateNamedParametersAndCommit() {
		try (SqlSession session = factory.openSession()) {
			WriteMapper mapper = session.getMapper(WriteMapper.class);
			assertEquals(Integer.valueOf(1), mapper.update(1L, null, "Updated"));
			assertEquals(Integer.valueOf(0), mapper.update(999L, 99, "Missing"));
			assertUser(mapper.find(1L), 1L, "Updated", null);
			assertUser(mapper.find(2L), 2L, "Bob", 25);
			session.commit();
		}
		assertUser(readCommitted(1L), 1L, "Updated", null);
		assertUser(readCommitted(2L), 2L, "Bob", 25);
	}

	@Test
	public void testDeleteSingleParameterAndCommit() {
		try (SqlSession session = factory.openSession()) {
			WriteMapper mapper = session.getMapper(WriteMapper.class);
			assertEquals(1, mapper.delete(1L));
			assertEquals(0, mapper.delete(999L));
			assertNull(mapper.find(1L));
			session.commit();
		}
		assertNull(readCommitted(1L));
		assertUser(readCommitted(2L), 2L, "Bob", 25);
	}

	@Test
	public void testAllThreeWritesShareRollback() {
		try (SqlSession session = factory.openSession()) {
			WriteMapper mapper = session.getMapper(WriteMapper.class);
			writeAll(mapper);
			session.rollback();
			assertUser(mapper.find(1L), 1L, "Alice", 20);
			assertUser(mapper.find(2L), 2L, "Bob", 25);
			assertNull(mapper.find(3L));
		}
		assertOriginalData();
	}

	@Test
	public void testCloseRollsBackAllThreeWrites() {
		try (SqlSession session = factory.openSession()) {
			writeAll(session.getMapper(WriteMapper.class));
		}
		assertOriginalData();
	}

	@Test
	public void testDuplicateInsertFailureCanRollbackEarlierUpdate() {
		try (SqlSession session = factory.openSession()) {
			WriteMapper mapper = session.getMapper(WriteMapper.class);
			assertEquals(Integer.valueOf(1), mapper.update(1L, 99, "Changed"));
			RuntimeException error = assertThrows(RuntimeException.class,
				() -> mapper.insert(user(2L, "Duplicate", 30)));
			Throwable cause = error;
			while (cause.getCause() != null) {
				cause = cause.getCause();
			}
			assertTrue(cause instanceof java.sql.SQLException);
			assertEquals("23505", ((java.sql.SQLException) cause).getSQLState());
			session.rollback();
		}
		assertOriginalData();
	}

	@Test
	public void testAutoCommitPersistsAllThreeWrites() {
		try (SqlSession session = factory.openSession(true)) {
			writeAll(session.getMapper(WriteMapper.class));
		}
		assertUser(readCommitted(1L), 1L, "Changed", 30);
		assertNull(readCommitted(2L));
		assertUser(readCommitted(3L), 3L, "Carol", 40);
	}

	@Test
	public void testDeleteWithoutParametersReturnsAffectedRowCount() {
		try (SqlSession session = factory.openSession()) {
			WriteMapper mapper = session.getMapper(WriteMapper.class);
			assertEquals(2, mapper.deleteAll());
			assertEquals(0, mapper.deleteAll());
			assertNull(mapper.find(1L));
			assertNull(mapper.find(2L));
			session.rollback();
		}
		assertOriginalData();
	}

	private void writeAll(WriteMapper mapper) {
		assertEquals(1, mapper.insert(user(3L, "Carol", 40)));
		assertEquals(Integer.valueOf(1), mapper.update(1L, 30, "Changed"));
		assertEquals(1, mapper.delete(2L));
		assertUser(mapper.find(3L), 3L, "Carol", 40);
		assertUser(mapper.find(1L), 1L, "Changed", 30);
		assertNull(mapper.find(2L));
	}

	private User readCommitted(Long id) {
		try (SqlSession session = factory.openSession()) {
			return session.getMapper(WriteMapper.class).find(id);
		}
	}

	private void assertOriginalData() {
		assertUser(readCommitted(1L), 1L, "Alice", 20);
		assertUser(readCommitted(2L), 2L, "Bob", 25);
		assertNull(readCommitted(3L));
	}

	private static User user(Long id, String name, Integer age) {
		User user = new User();
		user.setId(id);
		user.setName(name);
		user.setAge(age);
		return user;
	}

	private static void assertUser(User user, Long id, String name, Integer age) {
		assertNotNull(user);
		assertEquals(id, user.getId());
		assertEquals(name, user.getName());
		assertEquals(age, user.getAge());
	}
}
