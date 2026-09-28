package org.batis.session;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

import org.batis.annotations.Param;
import org.batis.entity.User;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class SqlSessionTransactionTest {

	public interface TransactionMapper {
		User selectOne(@Param("id") Long id);
		int insert(User user);
		int updateAge(@Param("id") Long id, @Param("age") Integer age);
		int deleteById(@Param("id") Long id);
	}

	private Connection keeper;
	private SqlSessionFactory factory;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:transaction_" + UUID.randomUUID());
		// 此连接仅负责初始化并保持内存库存活，不参与被测事务。
		keeper = dataSource.getConnection();
		try (Statement statement = keeper.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20)");
		}

		Configuration configuration = new Configuration();
		configuration.setDataSource(dataSource);
		configuration.addMapper(TransactionMapper.class);
		// 此处显式注册命令类型以独立验证事务，写操作注解由 MapperWriteAnnotationTest 覆盖。
		register(configuration, "selectOne", SqlCommandType.SELECT,
			"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = #{id}");
		register(configuration, "insert", SqlCommandType.INSERT,
			"INSERT INTO users (id, name, age) VALUES (#{id}, #{name}, #{age})");
		register(configuration, "updateAge", SqlCommandType.UPDATE,
			"UPDATE users SET age = #{age} WHERE id = #{id}");
		register(configuration, "deleteById", SqlCommandType.DELETE,
			"DELETE FROM users WHERE id = #{id}");
		register(configuration, "deleteAll", SqlCommandType.DELETE, "DELETE FROM users");
		factory = new DefaultSqlSessionFactory(configuration);
	}

	@After
	public void tearDown() throws Exception {
		if (keeper != null) {
			keeper.close();
		}
	}

	@Test
	public void testManualCommitMakesBothWritesVisible() {
		try (SqlSession session = factory.openSession(false)) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.insert(user(2L, "Bob", 25)));
			assertEquals(1, mapper.updateAge(1L, 21));
			// 同一事务能读取自己的修改，独立 Session 此时只能看到已提交的数据。
			assertUser(mapper.selectOne(2L), 2L, "Bob", 25);
			assertUser(mapper.selectOne(1L), 1L, "Alice", 21);
			assertNull(readCommitted(2L));
			assertUser(readCommitted(1L), 1L, "Alice", 20);

			session.commit();
			assertUser(readCommitted(2L), 2L, "Bob", 25);
			assertUser(readCommitted(1L), 1L, "Alice", 21);
		}
		assertUser(readCommitted(2L), 2L, "Bob", 25);
		assertUser(readCommitted(1L), 1L, "Alice", 21);
	}

	@Test
	public void testManualRollbackUndoesBothWrites() {
		try (SqlSession session = factory.openSession(false)) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.insert(user(2L, "Bob", 25)));
			assertEquals(1, mapper.updateAge(1L, 99));
			assertUser(mapper.selectOne(1L), 1L, "Alice", 99);
			session.rollback();
			assertNull(mapper.selectOne(2L));
			assertUser(mapper.selectOne(1L), 1L, "Alice", 20);
			assertNull(readCommitted(2L));
			assertUser(readCommitted(1L), 1L, "Alice", 20);
		}
	}

	@Test
	public void testDefaultSessionCloseRollsBackUncommittedWrites() {
		// 无参 openSession() 默认也是手动提交模式。
		try (SqlSession session = factory.openSession()) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.insert(user(2L, "Bob", 25)));
			assertEquals(1, mapper.updateAge(1L, 99));
			assertNull(readCommitted(2L));
			// 故意不调用 commit，由 close 回滚。
		}
		assertNull(readCommitted(2L));
		assertUser(readCommitted(1L), 1L, "Alice", 20);
	}

	@Test
	public void testManualRollbackAfterSqlFailureUndoesEarlierWrite() {
		try (SqlSession session = factory.openSession(false)) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.insert(user(2L, "Bob", 25)));
			RuntimeException error = assertThrows(RuntimeException.class,
				() -> mapper.insert(user(1L, "Duplicate", 30)));
			assertSqlConstraintFailure(error);
			// 用户处理失败并主动回滚整个事务，而不仅是失败的那一条 SQL。
			session.rollback();
			assertNull(mapper.selectOne(2L));
			assertNull(readCommitted(2L));
			assertUser(readCommitted(1L), 1L, "Alice", 20);
		}
	}

	@Test
	public void testAutoCommitPersistsWritesWithoutExplicitCommit() {
		try (SqlSession session = factory.openSession(true)) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.insert(user(2L, "Bob", 25)));
			assertUser(readCommitted(2L), 2L, "Bob", 25);
			assertEquals(1, mapper.updateAge(1L, 21));
			assertUser(readCommitted(1L), 1L, "Alice", 21);

			// 自动提交后，普通回滚和强制请求回滚都不能撤销已经提交的数据。
			session.rollback();
			session.rollback(true);
			assertUser(readCommitted(2L), 2L, "Bob", 25);
			assertUser(readCommitted(1L), 1L, "Alice", 21);
		}
		assertUser(readCommitted(2L), 2L, "Bob", 25);
		assertUser(readCommitted(1L), 1L, "Alice", 21);
	}

	@Test
	public void testAutoCommitFailureDoesNotUndoEarlierWrite() {
		try (SqlSession session = factory.openSession(true)) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.insert(user(2L, "Bob", 25)));
			RuntimeException error = assertThrows(RuntimeException.class,
				() -> mapper.insert(user(1L, "Duplicate", 30)));
			assertSqlConstraintFailure(error);
			session.rollback();
		}
		assertUser(readCommitted(2L), 2L, "Bob", 25);
		assertUser(readCommitted(1L), 1L, "Alice", 20);
	}

	@Test
	public void testDeleteWithParameterCommitsOnlyMatchingRow() {
		try (SqlSession seed = factory.openSession(true)) {
			assertEquals(1, seed.getMapper(TransactionMapper.class).insert(user(2L, "Bob", 25)));
		}
		try (SqlSession session = factory.openSession(false)) {
			// 直接覆盖 SqlSession.delete(statement, parameter) 入口。
			String statement = TransactionMapper.class.getName() + ".deleteById";
			assertEquals(1, session.delete(statement, Map.of("id", 1L)));
			assertEquals(0, session.delete(statement, Map.of("id", 1L)));
			assertEquals(0, session.delete(statement, Map.of("id", 999L)));
			assertNull(session.getMapper(TransactionMapper.class).selectOne(1L));
			assertUser(readCommitted(1L), 1L, "Alice", 20);
			session.commit();
		}
		assertNull(readCommitted(1L));
		assertUser(readCommitted(2L), 2L, "Bob", 25);
	}

	@Test
	public void testDeleteWithoutParameterRollsBackAllRows() {
		try (SqlSession seed = factory.openSession(true)) {
			assertEquals(1, seed.getMapper(TransactionMapper.class).insert(user(2L, "Bob", 25)));
		}
		try (SqlSession session = factory.openSession(false)) {
			String statement = TransactionMapper.class.getName() + ".deleteAll";
			assertEquals(2, session.delete(statement));
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertNull(mapper.selectOne(1L));
			assertNull(mapper.selectOne(2L));
			assertEquals(0, session.delete(statement));
			session.rollback();
			assertUser(mapper.selectOne(1L), 1L, "Alice", 20);
			assertUser(mapper.selectOne(2L), 2L, "Bob", 25);
		}
		assertUser(readCommitted(1L), 1L, "Alice", 20);
		assertUser(readCommitted(2L), 2L, "Bob", 25);
	}

	@Test
	public void testCloseRollsBackUncommittedDelete() {
		try (SqlSession session = factory.openSession()) {
			assertEquals(1, session.delete(
				TransactionMapper.class.getName() + ".deleteById", Map.of("id", 1L)));
			assertNull(session.getMapper(TransactionMapper.class).selectOne(1L));
			// 不提交，关闭时应恢复被删除的数据。
		}
		assertUser(readCommitted(1L), 1L, "Alice", 20);
	}

	@Test
	public void testAutoCommitDeleteCannotBeRolledBack() {
		try (SqlSession session = factory.openSession(true)) {
			assertEquals(1, session.delete(TransactionMapper.class.getName() + ".deleteAll"));
			assertNull(readCommitted(1L));
			session.rollback();
			assertNull(readCommitted(1L));
		}
		assertNull(readCommitted(1L));
	}

	@Test
	public void testMapperDeleteDispatchesDeleteCommand() {
		try (SqlSession session = factory.openSession(false)) {
			TransactionMapper mapper = session.getMapper(TransactionMapper.class);
			assertEquals(1, mapper.deleteById(1L));
			assertEquals(0, mapper.deleteById(999L));
			assertNull(mapper.selectOne(1L));
			session.rollback();
			assertUser(mapper.selectOne(1L), 1L, "Alice", 20);
		}
		assertUser(readCommitted(1L), 1L, "Alice", 20);
	}

	private User readCommitted(Long id) {
		// 每次使用独立 Session，避免把当前事务看到的修改误认为已经提交。
		try (SqlSession observer = factory.openSession(true)) {
			return observer.getMapper(TransactionMapper.class).selectOne(id);
		}
	}

	private static void register(Configuration configuration, String method, SqlCommandType type, String sql) {
		MappedStatement statement = new MappedStatement(
			TransactionMapper.class.getName() + "." + method, sql, User.class);
		statement.setSqlCommandType(type);
		configuration.addMappedStatement(statement);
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

	private static void assertSqlConstraintFailure(Throwable error) {
		while (error.getCause() != null) {
			error = error.getCause();
		}
		assertTrue(error instanceof SQLException);
		assertEquals("23505", ((SQLException) error).getSQLState());
	}
}
