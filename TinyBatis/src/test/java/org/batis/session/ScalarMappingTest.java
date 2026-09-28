package org.batis.session;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.batis.annotations.Select;
import org.batis.entity.User;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class ScalarMappingTest {

	public interface ScalarMapper {
		@Select("SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = #{id}")
		User findUser(Long id);

		@Select("SELECT COUNT(*) FROM users")
		Long count();

		@Select("SELECT COUNT(*) FROM users")
		long primitiveCount();

		@Select("SELECT name FROM users WHERE id = #{id}")
		String findName(Long id);

		@Select("SELECT id FROM users WHERE name = #{name}")
		Long findId(String name);

		@Select("SELECT age FROM users WHERE id = #{id}")
		Integer findAge(Long id);

		@Select("SELECT age FROM users WHERE id = #{id}")
		int findPrimitiveAge(long id);

		@Select("SELECT active FROM users WHERE id = #{id}")
		Boolean findActive(Long id);

		@Select("SELECT active FROM users WHERE id = #{id}")
		boolean findPrimitiveActive(long id);

		@Select("SELECT name FROM users WHERE age >= #{age} ORDER BY id")
		List<String> findNames(Integer age);

		@Select("SELECT name FROM users WHERE active = #{active} ORDER BY id")
		List<String> findNamesByActive(Boolean active);

		@Select("SELECT age FROM users ORDER BY id")
		List<Integer> findAges();

		@Select("SELECT name FROM users ORDER BY id")
		String findSingleName();
	}

	private Connection connection;
	private SqlSession session;
	private ScalarMapper mapper;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:scalar_mapping_" + UUID.randomUUID());
		connection = dataSource.getConnection();
		try (Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT, active BOOLEAN)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20, TRUE), (2, 'Bob', 25, FALSE), (3, NULL, NULL, NULL)");
		}
		Configuration configuration = new Configuration();
		configuration.setDataSource(dataSource);
		configuration.addMapper(ScalarMapper.class);
		session = new DefaultSqlSessionFactory(configuration).openSession();
		mapper = session.getMapper(ScalarMapper.class);
	}

	@After
	public void tearDown() throws Exception {
		try {
			if (session != null) {
				session.close();
			}
		} finally {
			if (connection != null) {
				connection.close();
			}
		}
	}

	@Test
	public void testUnannotatedLongParameterPreservesAllBeanFields() {
		User alice = mapper.findUser(1L);
		assertEquals(Long.valueOf(1), alice.getId());
		assertEquals("Alice", alice.getName());
		assertEquals(Integer.valueOf(20), alice.getAge());
		User bob = mapper.findUser(2L);
		assertEquals(Long.valueOf(2), bob.getId());
		assertEquals("Bob", bob.getName());
		assertEquals(Integer.valueOf(25), bob.getAge());
		assertNotSame(alice, bob);
	}

	@Test
	public void testCountMapsToBoxedAndPrimitiveLong() {
		assertEquals(Long.valueOf(3), mapper.count());
		assertEquals(3L, mapper.primitiveCount());
	}

	@Test
	public void testStringParameterAndStringResult() {
		assertEquals("Alice", mapper.findName(1L));
		assertEquals(Long.valueOf(2), mapper.findId("Bob"));
		assertNull(mapper.findId("' OR 1=1 --"));
	}

	@Test
	public void testIntegerResultsAndParameter() {
		assertEquals(Integer.valueOf(20), mapper.findAge(1L));
		assertEquals(25, mapper.findPrimitiveAge(2L));
		assertEquals(Arrays.asList("Bob"), mapper.findNames(21));
	}

	@Test
	public void testBooleanResultsAndParameter() {
		assertEquals(Boolean.TRUE, mapper.findActive(1L));
		assertEquals(Boolean.FALSE, mapper.findActive(2L));
		assertTrue(mapper.findPrimitiveActive(1L));
		assertFalse(mapper.findPrimitiveActive(2L));
		assertEquals(Arrays.asList("Alice"), mapper.findNamesByActive(true));
		assertEquals(Arrays.asList("Bob"), mapper.findNamesByActive(false));
	}

	@Test
	public void testScalarListMapsEveryRowAndPreservesNull() {
		assertEquals(Arrays.asList("Alice", "Bob"), mapper.findNames(20));
		assertEquals(Arrays.asList(20, 25, null), mapper.findAges());
		assertTrue(mapper.findNames(100).isEmpty());
	}

	@Test
	public void testSqlNullIsPreservedForReferenceResults() {
		assertNull(mapper.findName(3L));
		assertNull(mapper.findAge(3L));
		assertNull(mapper.findActive(3L));
		User user = mapper.findUser(3L);
		assertEquals(Long.valueOf(3), user.getId());
		assertNull(user.getName());
		assertNull(user.getAge());
	}

	@Test
	public void testMissingRowReturnsNullForReferenceResults() {
		assertNull(mapper.findName(999L));
		assertNull(mapper.findAge(999L));
		assertNull(mapper.findActive(999L));
		assertNull(mapper.findUser(999L));
	}

	@Test
	public void testNullSingleParameterIsBoundAsSqlNull() {
		assertNull(mapper.findName(null));
		assertTrue(mapper.findNames(null).isEmpty());
	}

	@Test
	public void testSqlNullCannotBecomePrimitiveDefaultValue() {
		RuntimeException error = assertThrows(RuntimeException.class, () -> mapper.findPrimitiveAge(3L));
		assertTrue(error.getCause() instanceof IllegalArgumentException);
		assertTrue(error.getCause().getMessage().contains("SQL NULL"));
		assertTrue(error.getCause().getMessage().contains("int"));
	}

	@Test
	public void testMissingRowReportsPrimitiveReturnTypeClearly() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> mapper.findPrimitiveAge(999L));
		assertTrue(error.getMessage().contains("findPrimitiveAge"));
		assertTrue(error.getMessage().contains("int"));
	}

	@Test
	public void testScalarSelectOneRejectsMultipleRows() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> mapper.findSingleName());
		assertTrue(error.getMessage().contains("found: 3"));
	}
}
