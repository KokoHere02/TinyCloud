# TinyBoot + TinyBatisSpring 示例

在 IDE 中运行 `org.springframework.exampleboot.TinyBatisBootExample.main()`，使用 JDK 24。
这是一个命令行示例，默认不启动 Tomcat，运行后自动关闭容器。

配置来自 `src/main/resources/application.properties`，默认使用 H2 内存数据库：

```properties
spring.datasource.url=jdbc:h2:mem:demo
spring.datasource.username=sa
spring.datasource.password=
spring.datasource.driver-class-name=org.h2.Driver
tinybatis.enabled=true
spring.main.web-application-type=none
```

示例使用 `@SpringBootApplication`、`@MapperScan` 和 `@EnableTransactionManagement`。
DataSource 由本示例的 `DataSourceAutoConfiguration` 创建，数据库属性通过 `DataSourceProperties` 绑定。
该配置由 `META-INF/tinyboot/AutoConfiguration.imports` 发现，无需在启动类手写 DataSource Bean。
SqlSessionFactory、SqlSessionTemplate 和事务管理器由自动配置模块提供。
Mapper 显式引用共享的 `sqlSessionTemplate`；事务方法通过容器提供的 Service 代理调用。

预期输出包含：

```text
提交后查询: committed
捕获预期异常: demo rollback
回滚后查询: null
```

示例使用专用表 `tinyboot_demo_users`，默认 H2 内存数据库会在连接关闭后释放。
命令行参数可以覆盖属性，例如 `--spring.datasource.url=jdbc:h2:mem:another_demo`。

在项目根目录执行示例的自动验证：

```text
mvn -pl TinyExample -am test -Dtest=TinyBatisBootExampleTest -Dsurefire.failIfNoSpecifiedTests=false
```

原来的 `org.springframework.example.Application` 仍是 XML/Tomcat 示例入口。
