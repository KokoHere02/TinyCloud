package org.springframework.exampleboot;

import java.sql.Connection;
import javax.sql.DataSource;

import org.springframework.batis.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.exampleboot.mapper.DemoUserMapper;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;

/** Run this main method to demonstrate TinyBoot + TinyBatisSpring with an in-memory database. */
@SpringBootApplication
@EnableTransactionManagement
@MapperScan(basePackages = "org.springframework.exampleboot.mapper",
    sqlSessionTemplateRef = "sqlSessionTemplate")
public class TinyBatisBootExample {
    @Bean
    public DemoUserService demoUserService(DemoUserMapper mapper) {
        return new DemoUserService(mapper);
    }

    public static void main(String[] args) throws Exception {
        ConfigurableApplicationContext context = SpringApplication.run(TinyBatisBootExample.class, args);
        try {
            // Keep the H2 database alive while Mapper operations open and close their own connections.
            try (Connection keeper = context.getBean(DataSource.class).getConnection()) {
                try (var statement = keeper.createStatement()) {
                    statement.execute("CREATE TABLE IF NOT EXISTS tinyboot_demo_users "
                        + "(id BIGINT PRIMARY KEY, name VARCHAR(50))");
                }
                DemoUserMapper mapper = context.getBean(DemoUserMapper.class);
                DemoUserOperations service = context.getBean(DemoUserOperations.class);
                long committedId = System.currentTimeMillis();
                long rolledBackId = committedId + 1;

                service.insert(committedId, "committed");
                System.out.println("提交后查询: " + mapper.findName(committedId));

                try {
                    service.insertAndFail(rolledBackId, "rolled-back");
                    throw new AssertionError("Expected the example service to throw");
                } catch (IllegalStateException expected) {
                    if (!"demo rollback".equals(expected.getMessage())) throw expected;
                    System.out.println("捕获预期异常: " + expected.getMessage());
                }
                String rolledBackName = mapper.findName(rolledBackId);
                System.out.println("回滚后查询: " + rolledBackName);
                if (rolledBackName != null) {
                    throw new IllegalStateException("Transaction rollback did not remove the inserted row");
                }
            }
        } finally {
            context.close();
        }
    }

    public interface DemoUserOperations {
        int insert(long id, String name);
        void insertAndFail(long id, String name);
    }

    // The interface allows the existing transaction infrastructure to use a JDK proxy.
    public static class DemoUserService implements DemoUserOperations {
        private final DemoUserMapper mapper;
        public DemoUserService(DemoUserMapper mapper) { this.mapper = mapper; }

        @Override @Transactional
        public int insert(long id, String name) { return mapper.insert(id, name); }

        @Override @Transactional
        public void insertAndFail(long id, String name) {
            mapper.insert(id, name);
            throw new IllegalStateException("demo rollback");
        }
    }
}
