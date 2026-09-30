package org.batis.integration;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import javax.sql.DataSource;

import org.batis.annotations.Param;
import org.batis.entity.User;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.batis.session.SqlSessionFactoryBuilder;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

/** 显式执行：mvn -o -pl TinyBatis -Dtest=LocalMysqlIT test。 */
public class LocalMysqlIT {

    public interface LocalMapper {
        int insert(User user);
        User find(@Param("id") Long id);
        List<User> search(@Param("ids") List<Long> ids, @Param("name") String name,
                          @Param("age") Integer age, @Param("forceAge") Boolean forceAge);
        int update(User user);
        int delete(@Param("ids") List<Long> ids);
    }

    private static final AtomicLong IDS = new AtomicLong(System.currentTimeMillis() * 1000);
    private static SqlSessionFactory factory;
    private static DataSource dataSource;
    private List<Long> ids;

    @BeforeClass
    public static void loadXmlAndPrepareTable() throws Exception {
        // 必须从总配置文件进入，不能用 Java 手工注册 Mapper 或 MappedStatement。
        try (InputStream input = LocalMysqlIT.class.getResourceAsStream("/mysql/tinybatis-config.xml")) {
            assertNotNull(input);
            factory = new SqlSessionFactoryBuilder().build(input);
        }
        try (SqlSession session = factory.openSession()) {
            assertTrue(session.getConfiguration().hasMapper(LocalMapper.class));
            dataSource = session.getConfiguration().getDataSource();
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            assertEquals("tiny_batis", connection.getCatalog());
            System.out.println("Local database: " + connection.getMetaData().getDatabaseProductName()
                    + " " + connection.getMetaData().getDatabaseProductVersion()
                    + ", schema=" + connection.getCatalog());
            try (ResultSet tables = statement.executeQuery("SHOW TABLES")) {
                while (tables.next()) {
                    System.out.println("Existing table: " + tables.getString(1));
                }
            }
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS tinybatis_integration_user (
                        id BIGINT PRIMARY KEY,
                        name VARCHAR(100),
                        age INT
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
        }
    }

    @Before
    public void seedThroughMapper() {
        ids = List.of(IDS.incrementAndGet(), IDS.incrementAndGet(), IDS.incrementAndGet(), IDS.incrementAndGet());
        try (SqlSession session = factory.openSession()) {
            LocalMapper mapper = session.getMapper(LocalMapper.class);
            assertEquals(1, mapper.insert(user(ids.get(0), "张三", 20)));
            assertEquals(1, mapper.insert(user(ids.get(1), "Bob", 25)));
            assertEquals(1, mapper.insert(user(ids.get(2), "张三", 30)));
            assertEquals(1, mapper.insert(user(ids.get(3), "Nullable", null)));
            session.commit();
        }
    }

    @After
    public void cleanOnlyThisTestsRows() throws Exception {
        if (ids == null) {
            return;
        }
        // 清理用原生 JDBC，避免被测 delete 出错时影响后续重复执行。
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM tinybatis_integration_user WHERE id = ?")) {
            for (Long id : ids) {
                statement.setLong(1, id);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    @Test
    public void xmlDynamicQueriesBindCollectionsAndNamedParameters() {
        try (SqlSession session = factory.openSession()) {
            LocalMapper mapper = session.getMapper(LocalMapper.class);
            assertEquals(ids, rowIds(mapper.search(ids, null, null, false)));
            assertEquals(List.of(ids.get(0), ids.get(2)), rowIds(mapper.search(ids, "张三", null, false)));
            assertEquals(List.of(ids.get(2)), rowIds(mapper.search(ids, "张三", 25, false)));
            assertEquals(List.of(ids.get(1), ids.get(2)), rowIds(mapper.search(ids, "", 25, false)));
            assertEquals(ids, rowIds(mapper.search(ids, null, 17, false)));
            assertEquals(ids.subList(0, 3), rowIds(mapper.search(ids, null, 17, true)));
            assertEquals(List.of(ids.get(0), ids.get(2)), rowIds(mapper.search(
                    Arrays.asList(ids.get(0), null, ids.get(2)), null, null, false)));
            assertTrue(mapper.search(ids, "' OR 1=1 --", null, false).isEmpty());
            assertNull(mapper.find(ids.get(3)).getAge());
            assertThrows(IllegalArgumentException.class, () -> mapper.search(List.of(), null, null, false));
        }
    }

    @Test
    public void dynamicUpdatesCommitAndPreserveUnspecifiedFields() throws Exception {
        try (SqlSession session = factory.openSession()) {
            LocalMapper mapper = session.getMapper(LocalMapper.class);
            assertEquals(1, mapper.update(user(ids.get(0), "修改姓名", null)));
            assertUser(mapper.find(ids.get(0)), "修改姓名", 20);
            assertEquals(1, mapper.update(user(ids.get(0), null, 35)));
            assertUser(mapper.find(ids.get(0)), "修改姓名", 35);
            assertEquals(1, mapper.update(user(ids.get(0), "Both", 40)));
            assertUser(mapper.find(ids.get(0)), "Both", 40);
            // 独立 JDBC 连接核对提交前后的可见性。
            assertJdbcUser(ids.get(0), "张三", 20);
            session.commit();
        }
        assertJdbcUser(ids.get(0), "Both", 40);
        assertJdbcUser(ids.get(1), "Bob", 25);
    }

    @Test
    public void updatesAndForeachDeletesRollbackAndCloseRollsBack() throws Exception {
        try (SqlSession session = factory.openSession()) {
            LocalMapper mapper = session.getMapper(LocalMapper.class);
            assertEquals(1, mapper.update(user(ids.get(0), "Rollback", 99)));
            assertEquals(2, mapper.delete(List.of(ids.get(1), ids.get(2))));
            assertNull(mapper.find(ids.get(1)));
            session.rollback();
            assertUser(mapper.find(ids.get(0)), "张三", 20);
            assertUser(mapper.find(ids.get(1)), "Bob", 25);
            assertEquals(1, mapper.update(user(ids.get(0), "Close", 88)));
        }
        assertJdbcUser(ids.get(0), "张三", 20);
    }

    @Test
    public void emptySetIsRejectedAndForeachDeleteCommits() throws Exception {
        try (SqlSession session = factory.openSession()) {
            LocalMapper mapper = session.getMapper(LocalMapper.class);
            RuntimeException error = assertThrows(RuntimeException.class,
                    () -> mapper.update(user(ids.get(0), null, null)));
            assertTrue(error.getCause() instanceof IllegalArgumentException);
            assertEquals("No fields to update.", error.getCause().getMessage());
            assertUser(mapper.find(ids.get(0)), "张三", 20);
            assertEquals(2, mapper.delete(List.of(ids.get(0), ids.get(2))));
            session.commit();
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM tinybatis_integration_user WHERE id IN (?, ?)")) {
            statement.setLong(1, ids.get(0));
            statement.setLong(2, ids.get(2));
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt(1));
            }
        }
        assertJdbcUser(ids.get(1), "Bob", 25);
    }

    private static void assertJdbcUser(Long id, String name, Integer age) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT name, age FROM tinybatis_integration_user WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(name, rows.getString("name"));
                assertEquals(age, rows.getObject("age", Integer.class));
                assertFalse(rows.next());
            }
        }
    }

    private static void assertUser(User user, String name, Integer age) {
        assertNotNull(user);
        assertEquals(name, user.getName());
        assertEquals(age, user.getAge());
    }

    private static List<Long> rowIds(List<User> users) {
        return users.stream().map(User::getId).toList();
    }

    private static User user(Long id, String name, Integer age) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setAge(age);
        return user;
    }
}
