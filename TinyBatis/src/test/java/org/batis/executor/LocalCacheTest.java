package org.batis.executor;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.scripting.xmltags.XMLScriptBuilder;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.dom4j.DocumentHelper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/** 使用真实 H2 执行 SQL，代理仅统计 JDBC 调用，不模拟查询结果。 */
public class LocalCacheTest {
    private Connection keeper;
    private Configuration configuration;
    private SqlSessionFactory factory;
    private int queries;
    private int prepares;

    @Before
    public void setUp() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:local_cache_" + UUID.randomUUID());
        keeper = source.getConnection();
        execute("CREATE TABLE users (id BIGINT PRIMARY KEY, age INT)");
        execute("INSERT INTO users VALUES (1, 20), (2, 25), (3, NULL)");
        DataSource tracked = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class}, (proxy, method, args) -> {
                    Object result = invoke(source, method, args);
                    return result instanceof Connection connection ? track(connection) : result;
                });
        configuration = new Configuration();
        configuration.setDataSource(tracked);
        register("age", "SELECT age FROM users WHERE id = #{id}", Integer.class, SqlCommandType.SELECT);
        register("ageAlias", "SELECT age FROM users WHERE id = #{id}", Integer.class, SqlCommandType.SELECT);
        register("update", "UPDATE users SET age = #{age} WHERE id = #{id}", null, SqlCommandType.UPDATE);
        register("insert", "INSERT INTO users VALUES (#{id}, #{age})", null, SqlCommandType.INSERT);
        register("delete", "DELETE FROM users WHERE id = #{id}", null, SqlCommandType.DELETE);
        register("echo", "SELECT CAST(#{value} AS INTEGER)", Integer.class, SqlCommandType.SELECT);
        dynamic("dynamic", """
                SELECT id FROM users
                <where><if test="filter == true">AND age >= 25</if></where>
                ORDER BY id
                """, Long.class);
        dynamic("foreach", """
                SELECT <foreach collection="ids" item="item" separator=",">
                CAST(#{item} AS BIGINT)</foreach>
                """, Long.class);
        factory = new DefaultSqlSessionFactory(configuration);
    }

    @After
    public void tearDown() throws Exception {
        if (keeper != null) keeper.close();
    }

    @Test
    public void identicalQueryAndEmptyResultSkipJdbc() {
        try (SqlSession session = factory.openSession()) {
            List<Integer> first = session.selectList("age", Map.of("id", 1L));
            assertEquals(List.of(20), first);
            assertSame(first, session.selectList("age", Map.of("id", 1L)));
            assertEquals(1, queries);
            assertEquals(1, prepares);
            assertTrue(session.selectList("age", Map.of("id", 999L)).isEmpty());
            assertTrue(session.selectList("age", Map.of("id", 999L)).isEmpty());
            assertEquals(2, queries);
        }
    }

    @Test
    public void statementIdAndParameterValuesDistinguishEntries() {
        try (SqlSession session = factory.openSession()) {
            assertEquals(Integer.valueOf(20), session.selectOne("age", Map.of("id", 1L)));
            assertEquals(Integer.valueOf(25), session.selectOne("age", Map.of("id", 2L)));
            assertEquals(Integer.valueOf(20), session.selectOne("ageAlias", Map.of("id", 1L)));
            session.selectOne("age", Map.of("id", 1L));
            assertEquals(3, queries);
        }
    }

    @Test
    public void finalDynamicSqlDistinguishesQueriesWithoutBindings() {
        try (SqlSession session = factory.openSession()) {
            assertEquals(List.of(1L, 2L, 3L), session.selectList("dynamic", Map.of("filter", false)));
            assertEquals(List.of(2L), session.selectList("dynamic", Map.of("filter", true)));
            session.selectList("dynamic", Map.of("filter", false));
            assertEquals(2, queries);
        }
    }

    @Test
    public void foreachValuesOrderAndNullAreIncludedInKey() {
        try (SqlSession session = factory.openSession()) {
            assertEquals(Long.valueOf(10), session.selectOne("foreach", Map.of("ids", List.of(10L, 20L))));
            assertEquals(Long.valueOf(20), session.selectOne("foreach", Map.of("ids", List.of(20L, 10L))));
            assertNull(session.selectOne("foreach", Map.of("ids", Arrays.asList(null, 10L))));
            assertNull(session.selectOne("foreach", Map.of("ids", Arrays.asList(null, 10L))));
            assertEquals(Long.valueOf(10), session.selectOne("foreach", Map.of("ids", List.of(10L, 20L))));
            assertEquals(3, queries);
        }
    }

    @Test
    public void explicitClearAndSessionsHaveIndependentCaches() throws Exception {
        try (SqlSession first = factory.openSession(); SqlSession second = factory.openSession()) {
            first.selectOne("age", Map.of("id", 1L));
            second.selectOne("age", Map.of("id", 1L));
            assertEquals(2, queries);
            execute("UPDATE users SET age = 30 WHERE id = 1");
            assertEquals(Integer.valueOf(20), first.selectOne("age", Map.of("id", 1L)));
            first.clearLocalCache();
            assertEquals(Integer.valueOf(30), first.selectOne("age", Map.of("id", 1L)));
            assertEquals(Integer.valueOf(20), second.selectOne("age", Map.of("id", 1L)));
            assertEquals(3, queries);
        }
    }

    @Test
    public void allWriteCommandsInvalidateIncludingCachedEmptyResults() {
        try (SqlSession session = factory.openSession()) {
            session.selectOne("age", Map.of("id", 1L));
            assertEquals(1, session.update("update", Map.of("id", 1L, "age", 35)));
            assertEquals(Integer.valueOf(35), session.selectOne("age", Map.of("id", 1L)));
            assertNull(session.selectOne("age", Map.of("id", 4L)));
            assertEquals(1, session.insert("insert", Map.of("id", 4L, "age", 40)));
            assertEquals(Integer.valueOf(40), session.selectOne("age", Map.of("id", 4L)));
            assertEquals(1, session.delete("delete", Map.of("id", 4L)));
            assertNull(session.selectOne("age", Map.of("id", 4L)));
            assertEquals(5, queries);
        }
    }

    @Test
    public void readOnlyCommitAndRollbackClearEvenWithoutJdbcTransactionAction() {
        try (SqlSession session = factory.openSession()) {
            session.selectOne("age", Map.of("id", 1L));
            session.commit(); // dirty=false，执行器收到 required=false
            session.selectOne("age", Map.of("id", 1L));
            session.rollback();
            session.selectOne("age", Map.of("id", 1L));
            assertEquals(3, queries);
        }
    }

    @Test
    public void writeCommitAndRollbackDiscardTransactionalResults() {
        try (SqlSession session = factory.openSession()) {
            session.update("update", Map.of("id", 1L, "age", 99));
            assertEquals(Integer.valueOf(99), session.selectOne("age", Map.of("id", 1L)));
            session.rollback();
            assertEquals(Integer.valueOf(20), session.selectOne("age", Map.of("id", 1L)));
            session.update("update", Map.of("id", 1L, "age", 35));
            session.selectOne("age", Map.of("id", 1L));
            session.commit();
            assertEquals(Integer.valueOf(35), session.selectOne("age", Map.of("id", 1L)));
            assertEquals(4, queries);
        }
    }

    @Test
    public void autoCommitStillInvalidatesAndClosedSessionCannotServeCache() {
        SqlSession session = factory.openSession(true);
        try {
            session.selectOne("age", Map.of("id", 1L));
            session.commit();
            session.selectOne("age", Map.of("id", 1L));
            session.rollback();
            session.selectOne("age", Map.of("id", 1L));
            assertEquals(3, queries);
        } finally {
            session.close();
        }
        assertThrows(IllegalStateException.class, () -> session.selectOne("age", Map.of("id", 1L)));
        assertEquals(3, queries);
        try (SqlSession next = factory.openSession()) {
            next.selectOne("age", Map.of("id", 1L));
            assertEquals(4, queries);
        }
    }

    @Test
    public void queryFailuresAreNotCached() {
        register("primitive", "SELECT age FROM users WHERE id = 3", int.class, SqlCommandType.SELECT);
        try (SqlSession session = factory.openSession()) {
            for (int i = 0; i < 2; i++) {
                RuntimeException error = assertThrows(RuntimeException.class,
                        () -> session.selectList("primitive", null));
                assertTrue(error.getCause() instanceof IllegalArgumentException);
            }
            assertEquals(2, queries);
        }
    }

    @Test
    public void cacheKeyAndJdbcUseSameSingleGetterRead() {
        try (SqlSession session = factory.openSession()) {
            ChangingParameter parameter = new ChangingParameter();
            assertEquals(Integer.valueOf(1), session.selectOne("echo", parameter));
            assertEquals(1, parameter.reads);
            assertEquals(Integer.valueOf(1), session.selectOne("echo", Map.of("value", 1)));
            assertEquals(1, queries);
            assertNull(session.selectOne("echo", Collections.singletonMap("value", null)));
            assertNull(session.selectOne("echo", Collections.singletonMap("value", null)));
            assertEquals(2, queries);
        }
    }

    public static class ChangingParameter {
        private int reads;
        public Integer getValue() { return ++reads; }
    }

    private void register(String id, String sql, Class<?> type, SqlCommandType command) {
        configuration.addMappedStatement(new MappedStatement(id, sql, type, command));
    }

    private void dynamic(String id, String body, Class<?> type) throws Exception {
        configuration.addMappedStatement(new MappedStatement(id, new XMLScriptBuilder().parseScriptNode(
                DocumentHelper.parseText("<select>" + body + "</select>").getRootElement()), type, SqlCommandType.SELECT));
    }

    private void execute(String sql) throws Exception {
        try (Statement statement = keeper.createStatement()) { statement.execute(sql); }
    }

    private Connection track(Connection connection) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    Object result = invoke(connection, method, args);
                    if (method.getName().equals("prepareStatement")) {
                        prepares++;
                        PreparedStatement statement = (PreparedStatement) result;
                        return Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
                                new Class<?>[]{PreparedStatement.class}, (p, m, a) -> {
                                    if (m.getName().equals("executeQuery")) queries++;
                                    return invoke(statement, m, a);
                                });
                    }
                    return result;
                });
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException e) { throw e.getCause(); }
    }
}
