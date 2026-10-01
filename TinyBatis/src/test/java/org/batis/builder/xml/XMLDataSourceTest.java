package org.batis.builder.xml;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.batis.datasource.UnpooledDataSource;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.batis.session.SqlSessionFactoryBuilder;
import org.junit.Test;

import static org.junit.Assert.*;

public class XMLDataSourceTest {
    public interface DataSourceMapper {
        String findName(Long id);
    }

    @Test
    public void xmlWithoutDriverBuildsFactoryAndQueriesThroughMapper() throws Exception {
        assertXmlQuery(null);
    }

    @Test
    public void xmlWithExplicitDriverBuildsFactoryAndQueriesThroughMapper() throws Exception {
        assertXmlQuery("org.h2.Driver");
    }

    @Test
    public void xmlInvalidDriverIsReportedWhenConnectionIsRequested() throws Exception {
        SqlSessionFactory factory = build("missing.jdbc.Driver");
        try (SqlSession session = factory.openSession()) {
            UnpooledDataSource source = (UnpooledDataSource) session.getConfiguration().getDataSource();
            assertEquals("missing.jdbc.Driver", source.getDriver());
            SQLException error = assertThrows(SQLException.class, () -> {
                try (Connection ignored = source.getConnection()) { }
            });
            assertTrue(error.getCause() instanceof ClassNotFoundException);
        }
    }

    private static void assertXmlQuery(String driver) throws Exception {
        SqlSessionFactory factory = build(driver);
        try (SqlSession session = factory.openSession()) {
            assertTrue(session.getConfiguration().getDataSource() instanceof UnpooledDataSource);
            UnpooledDataSource source = (UnpooledDataSource) session.getConfiguration().getDataSource();
            assertEquals(driver, source.getDriver());
            assertEquals("sa", source.getUsername());
            assertEquals("", source.getPassword());
            // 保持连接打开，确保 H2 内存数据库在会话查询期间存在。
            try (Connection keeper = source.getConnection(); Statement statement = keeper.createStatement()) {
                statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(30))");
                statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice'), (2, 'Bob')");
                DataSourceMapper mapper = session.getMapper(DataSourceMapper.class);
                assertEquals("Alice", mapper.findName(1L));
                assertEquals("Bob", mapper.findName(2L));
                assertNull(mapper.findName(999L));
            }
        }
    }

    private static SqlSessionFactory build(String driver) throws Exception {
        String driverProperty = driver == null ? ""
            : "<property name=\"driver\" value=\"" + driver + "\"/>";
        String xml = """
            <configuration>
                <dataSource>
                    %s
                    <property name="url" value="jdbc:h2:mem:xml_datasource_%s"/>
                    <property name="username" value="sa"/>
                    <property name="password" value=""/>
                </dataSource>
                <mappers>
                    <mapper resource="mapper/DataSourceMapper.xml"/>
                </mappers>
            </configuration>
            """.formatted(driverProperty, UUID.randomUUID());
        try (ByteArrayInputStream input = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))) {
            return new SqlSessionFactoryBuilder().build(input);
        }
    }
}
