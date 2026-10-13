package org.springframework.batis.transaction;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.mapper.MapperFactoryBean;
import org.springframework.batis.spring.SqlSessionFactoryBean;
import org.springframework.batis.spring.SqlSessionHolder;
import org.springframework.batis.spring.SqlSessionTemplateTest.UserMapper;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

public class TransactionTimeoutIntegrationTest {
    private DataSource source;
    private Connection observer;
    private DataSourceTransactionManager manager;
    private org.batis.session.SqlSessionFactory factory;
    private UserMapper mapper;
    private final List<Connection> connections = new ArrayList<>();
    private final List<PreparedStatement> statements = new ArrayList<>();
    private final List<Integer> queryTimeouts = new ArrayList<>();
    private int queries;
    private int updates;

    @Before
    public void setUp() throws Exception {
        JdbcDataSource database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:timeout_" + UUID.randomUUID());
        observer = database.getConnection();
        try (var statement = observer.createStatement()) {
            statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50))");
            statement.execute("INSERT INTO users VALUES (1, 'Alice')");
        }
        source = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[]{DataSource.class},
            (proxy, method, args) -> {
                Object result = invoke(database, method, args);
                return result instanceof Connection connection ? track(connection) : result;
            });
        manager = new DataSourceTransactionManager(source);
        SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(source);
        factory = factoryBean.getObject();
        MapperFactoryBean<UserMapper> mapperBean = new MapperFactoryBean<>(UserMapper.class);
        mapperBean.setSqlSessionFactory(factory);
        mapperBean.afterPropertiesSet();
        mapper = mapperBean.getObject();
    }

    @After
    public void tearDown() throws Exception {
        try {
            SqlSessionHolder session = (SqlSessionHolder) TransactionSynchronizationManager.unbindResourceIfPossible(factory);
            if (session != null) session.getSqlSession().close();
        } finally {
            TransactionSynchronizationManager.unbindResourceIfPossible(source);
            if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
            for (Connection connection : connections) connection.close();
            observer.close();
        }
    }

    @Test
    public void queriesAndUpdatesReceiveRemainingBudgetRatherThanOriginalTimeout() throws Exception {
        TransactionStatus status = begin(60);
        holder().setTimeoutInMillis(5000);
        assertEquals("Alice", mapper.findName(1));
        holder().setTimeoutInMillis(2000);
        assertEquals(1, mapper.rename(1, "Updated"));
        assertEquals(2, queryTimeouts.size());
        assertTrue(queryTimeouts.get(0) > 0 && queryTimeouts.get(0) <= 5);
        assertTrue(queryTimeouts.get(1) > 0 && queryTimeouts.get(1) <= 2);
        assertTrue(queryTimeouts.get(0) > queryTimeouts.get(1));
        manager.commit(status);
        assertClosed();
    }

    @Test
    public void defaultTimeoutDoesNotSetStatementQueryTimeout() throws Exception {
        TransactionStatus status = manager.getTransaction();
        mapper.findName(1);
        mapper.rename(1, "Updated");
        assertTrue(queryTimeouts.isEmpty());
        assertFalse(holder().hasTimeout());
        manager.rollback(status);
        assertClosed();
    }

    @Test
    public void expiredTransactionCannotReturnCachedQueryResult() throws Exception {
        TransactionStatus status = begin(60);
        assertEquals("Alice", mapper.findName(1));
        assertEquals("Alice", mapper.findName(1));
        assertEquals(1, queries);
        holder().setTimeoutInMillis(-1);
        assertThrows(RuntimeException.class, () -> mapper.findName(1));
        assertTrue(holder().isRollbackOnly());
        assertEquals(1, queries);
        manager.rollback(status);
        assertClosed();
    }

    @Test
    public void expiredUpdateDoesNotExecuteAndClosesPreparedStatement() throws Exception {
        TransactionStatus status = begin(60);
        holder().setTimeoutInMillis(-1);
        assertThrows(RuntimeException.class, () -> mapper.rename(1, "Expired"));
        assertTrue(holder().isRollbackOnly());
        assertEquals(0, updates);
        assertEquals(1, statements.size());
        assertTrue(statements.get(0).isClosed());
        manager.rollback(status);
        assertClosed();
    }

    @Test
    public void commitTimeoutClosesSqlSessionAndRollsBackPreviousWrites() throws Exception {
        TransactionStatus status = begin(60);
        mapper.rename(1, "Uncommitted");
        holder().setTimeoutInMillis(-1);
        assertThrows(TransactionException.class, () -> manager.commit(status));
        assertTrue(status.isCompleted());
        try (var statement = observer.createStatement(); var result = statement.executeQuery("SELECT name FROM users WHERE id = 1")) {
            result.next();
            assertEquals("Alice", result.getString(1));
        }
        assertClosed();
    }

    private TransactionStatus begin(int timeout) {
        return manager.getTransaction(new TransactionDefinition() {
            @Override
            public int getTimeout() { return timeout; }
        });
    }

    private ConnectionHolder holder() {
        return (ConnectionHolder) TransactionSynchronizationManager.getResource(source);
    }

    private void assertClosed() throws Exception {
        assertFalse(TransactionSynchronizationManager.hasResource(source));
        assertFalse(TransactionSynchronizationManager.hasResource(factory));
        assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
        for (Connection connection : connections) assertTrue(connection.isClosed());
        for (PreparedStatement statement : statements) assertTrue(statement.isClosed());
    }

    private Connection track(Connection connection) {
        connections.add(connection);
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
            (proxy, method, args) -> {
                Object result = invoke(connection, method, args);
                if (!(result instanceof PreparedStatement statement)) return result;
                statements.add(statement);
                return Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(), new Class<?>[]{PreparedStatement.class},
                    (statementProxy, statementMethod, statementArgs) -> {
                        switch (statementMethod.getName()) {
                            case "setQueryTimeout" -> queryTimeouts.add((Integer) statementArgs[0]);
                            case "executeQuery" -> queries++;
                            case "executeUpdate" -> updates++;
                        }
                        return invoke(statement, statementMethod, statementArgs);
                    });
            });
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException error) {
            throw error.getTargetException();
        }
    }
}
