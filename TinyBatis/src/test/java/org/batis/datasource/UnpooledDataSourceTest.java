package org.batis.datasource;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.junit.Test;

import static org.junit.Assert.*;

public class UnpooledDataSourceTest {
    @Test
    public void discoversDriverWithoutExplicitClassName() throws Exception {
        UnpooledDataSource source = source(null);
        try (Connection connection = source.getConnection()) {
            assertQueryWorks(connection);
        }
    }

    @Test
    public void blankDriverAlsoUsesJdbcDiscovery() throws Exception {
        UnpooledDataSource source = source("   ");
        try (Connection connection = source.getConnection()) {
            assertQueryWorks(connection);
        }
    }

    @Test
    public void explicitDriverCanOpenConnection() throws Exception {
        UnpooledDataSource source = source("org.h2.Driver");
        try (Connection connection = source.getConnection()) {
            assertQueryWorks(connection);
        }
    }

    @Test
    public void invalidDriverFailsLazilyAndPreservesCauseForBothOverloads() {
        // 构造时不加载驱动；真正获取连接时才报告错误。
        UnpooledDataSource source = source("missing.jdbc.Driver");
        SQLException first = assertThrows(SQLException.class, () -> {
            try (Connection ignored = source.getConnection()) { }
        });
        SQLException second = assertThrows(SQLException.class, () -> {
            try (Connection ignored = source.getConnection("sa", "")) { }
        });
        for (SQLException error : new SQLException[] {first, second}) {
            assertTrue(error.getMessage().contains("missing.jdbc.Driver"));
            assertTrue(error.getCause() instanceof ClassNotFoundException);
        }
    }

    @Test
    public void explicitCredentialsOverrideDefaultsWithoutChangingConfiguration() throws Exception {
        UnpooledDataSource source = source(null);
        source.setUsername("configured_user");
        source.setPassword("configured_password");
        try (Connection keeper = source.getConnection()) {
            // 在同一个数据库中建立另一个用户，验证重载使用了传入的用户名和密码。
            try (Statement statement = keeper.createStatement()) {
                statement.execute("CREATE USER alternate PASSWORD 'alternate_password'");
            }
            try (Connection alternate = source.getConnection("alternate", "alternate_password")) {
                assertEquals("ALTERNATE", alternate.getMetaData().getUserName());
                assertQueryWorks(alternate);
            }
            assertEquals("configured_user", source.getUsername());
            assertEquals("configured_password", source.getPassword());
            try (Connection connection = source.getConnection()) {
                assertEquals("CONFIGURED_USER", connection.getMetaData().getUserName());
            }
        }
    }

    @Test
    public void eachCallCreatesIndependentConnectionAndClosingOneKeepsOtherUsable() throws Exception {
        UnpooledDataSource source = source(null);
        try (Connection first = source.getConnection(); Connection second = source.getConnection()) {
            assertNotSame(first, second);
            first.setAutoCommit(false);
            assertTrue(second.getAutoCommit());
            first.close();
            assertTrue(first.isClosed());
            assertFalse(second.isClosed());
            assertQueryWorks(second);
        }
    }

    @Test
    public void unknownJdbcUrlPropagatesSQLException() {
        UnpooledDataSource source = new UnpooledDataSource(null, "jdbc:tinybatis_missing:test");
        assertThrows(SQLException.class, () -> {
            try (Connection ignored = source.getConnection()) { }
        });
    }

    private static UnpooledDataSource source(String driver) {
        return new UnpooledDataSource(driver,
            "jdbc:h2:mem:unpooled_" + UUID.randomUUID(), "sa", "");
    }

    private static void assertQueryWorks(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT 42")) {
            assertTrue(result.next());
            assertEquals(42, result.getInt(1));
            assertFalse(result.next());
        }
    }
}
