package org.springframework.example;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.sql.DataSource;

import net.sf.cglib.proxy.Factory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.example.entity.User;
import org.springframework.example.mapper.UserMapper;
import org.springframework.example.service.UserServiceByTransaction;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

public class UserServiceV1ByTransactionTest {
    private DataSource dataSource;
    private Connection keeper;
    private ClassPathXmlApplicationContext factory;
    private UserServiceByTransaction service;

    @Before
    public void setUp() throws Exception {
        factory = new ClassPathXmlApplicationContext(new String[] {
                "classpath:annotation-infrastructure.xml", "classpath:transaction-test-datasource.xml",
                "classpath:transaction-context.xml"});
        dataSource = factory.getBean(DataSource.class);
        keeper = dataSource.getConnection();
        try (Statement statement = keeper.createStatement()) {
            statement.execute("create table user (id int primary key, name varchar(100), age int)");
        }
        service = factory.getBean(UserServiceByTransaction.class);
        assertTrue("Service must come from the container as a transaction proxy", service instanceof Factory);
    }

    @After
    public void tearDown() throws Exception {
        try {
            assertTrue(TransactionSynchronizationManager.getResourceMap().isEmpty());
            assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
        } finally {
            if (factory != null) factory.close();
            if (keeper != null) {
                try (Statement statement = keeper.createStatement()) { statement.execute("shutdown"); }
                finally { keeper.close(); }
            }
        }
    }

    @Test
    public void bothMapperInsertsCommit() throws Exception {
        assertEquals(2, service.insertTwoUsers(user(1), user(2)));
        assertEquals(2, databaseCount());
        UserMapper mapper = factory.getBean(UserMapper.class);
        assertEquals("user1", mapper.selectById(1).getFirst().getName());
        assertEquals("user2", mapper.selectById(2).getFirst().getName());
    }

    @Test
    public void exceptionRollsBackBothInsertsAndNextTransactionStillWorks() throws Exception {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.insertTwoUsersAndRollback(user(1), user(2)));
        assertEquals("演示事务回滚：两个用户都不会保存", failure.getMessage());
        assertEquals(0, databaseCount());
        assertTrue(factory.getBean(UserMapper.class).selectById(1).isEmpty());
        assertTrue(factory.getBean(UserMapper.class).selectById(2).isEmpty());
        // 相同 ID 再次插入成功，证明前两次插入没有留在数据库中。
        assertEquals(2, service.insertTwoUsers(user(1), user(2)));
        assertEquals(2, databaseCount());
    }

    private int databaseCount() throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("select count(*) from user")) {
            result.next();
            return result.getInt(1);
        }
    }

    private User user(int id) {
        User user = new User();
        user.setId(id);
        user.setName("user" + id);
        user.setAge(20);
        return user;
    }
}
