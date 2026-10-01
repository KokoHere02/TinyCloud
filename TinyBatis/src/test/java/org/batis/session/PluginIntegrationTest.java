package org.batis.session;

import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.batis.annotations.Select;
import org.batis.annotations.Update;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;

import static org.junit.Assert.*;

public class PluginIntegrationTest {
    public interface UserMapper {
        @Select("SELECT name FROM users WHERE id = #{id}")
        String findName(Long id);

        @Update("UPDATE users SET name = 'Changed' WHERE id = #{id}")
        int rename(Long id);
    }

    @Test
    public void bothSessionFactoryOverloadsUsePluginsIncludingCacheHits() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:plugins_" + UUID.randomUUID());
        try (Connection keeper = dataSource.getConnection(); Statement statement = keeper.createStatement()) {
            statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(30))");
            statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice')");
            Configuration configuration = new Configuration();
            configuration.setDataSource(dataSource);
            configuration.addMapper(UserMapper.class);
            List<String> calls = new ArrayList<>();
            configuration.addInterceptor(invocation -> {
                calls.add(invocation.method().getName());
                return invocation.proceed();
            });
            SqlSessionFactory factory = new DefaultSqlSessionFactory(configuration);
            try (SqlSession session = factory.openSession()) {
                UserMapper mapper = session.getMapper(UserMapper.class);
                assertEquals("Alice", mapper.findName(1L));
                // 绕过执行器修改数据库：第二次查询仍返回 Alice，证明命中了缓存。
                statement.executeUpdate("UPDATE users SET name = 'External' WHERE id = 1");
                assertEquals("Alice", mapper.findName(1L));
                assertEquals(1, mapper.rename(1L));
                assertEquals("Changed", mapper.findName(1L));
                session.commit();
            }
            assertEquals(List.of("query", "query", "update", "query"), calls);
            try (SqlSession session = factory.openSession(true)) {
                assertEquals("Changed", session.getMapper(UserMapper.class).findName(1L));
            }
            assertEquals(List.of("query", "query", "update", "query", "query"), calls);
        }
    }
}
