# TinyBatis

TinyBatis 是参考 MyBatis 编写的学习型持久层框架，目标是理解 Mapper 代理、SQL 解析、JDBC 执行、结果映射和事务之间的协作，不追求与 MyBatis 配置或 API 完全兼容。

本模块可以独立使用，不依赖 TinySpring。当前尚未提供将 Mapper 自动注册到 TinySpring、共享 Spring 事务连接的整合层。

## 环境与构建

- JDK 24，Maven；从仓库根目录执行下面的命令。
- 默认测试使用 H2 内存数据库，无须启动 MySQL。
- MySQL 驱动已声明为编译依赖；H2 当前为测试依赖。独立应用使用其他数据库时需要自行添加对应 JDBC 驱动。

```powershell
$env:JAVA_HOME = 'D:\java\jdk\24' # 按本机安装路径修改
$env:Path = "$env:JAVA_HOME/bin;$env:Path"
mvn -pl TinyBatis test
```

依赖已经下载到本地后，可以加 `-o` 离线运行。打包命令为 `mvn -pl TinyBatis package`。

## 当前能力

| 范围 | 已实现 |
| --- | --- |
| 配置 | XML 数据源与 Mapper 资源配置、Java Configuration 注册 |
| Mapper | JDK 动态代理、`@Param`、XML SQL、`@Select/@Insert/@Update/@Delete` |
| SQL | `#{}` 预编译绑定；`if/where/set/foreach` 动态 SQL 子集 |
| 查询结果 | 单对象、标量、`List<T>`；按列标签映射字段 |
| 类型转换 | Integer、Long、Double、Boolean、Character、String、BigDecimal、LocalDate、LocalDateTime；对应基本类型注册 |
| 事务 | 手动提交、回滚、关闭时回滚未提交写操作；可选自动提交 |
| 缓存 | SqlSession 范围的一级缓存，写操作及事务边界清理缓存 |
| 主键 | 单个 JavaBean、单行 INSERT 的生成键回填 |
| 插件 | Executor 的 query/update 拦截、拦截器链、计时与 SQL 日志 |
| 数据源 | 基于 DriverManager 的 UnpooledDataSource，可选显式加载驱动 |

`ResultMap` 数据结构和结果处理器已支持显式 column/property 映射，但 **XML resultMap 配置尚未完整接通**，详见下文限制。

## 查询执行链

```text
SqlSessionFactoryBuilder → Configuration → SqlSessionFactory
    → SqlSession → MapperProxy → MapperMethod
    → Executor 插件链 → SimpleExecutor（一级缓存）
    → StatementHandler
        ├── ParameterHandler → TypeHandler → PreparedStatement
        └── ResultSetHandler → TypeHandler → Java 对象

JdbcTransaction 管理会话使用的 Connection。
```

Statement 和 ResultSet 按执行关闭；Connection 按会话与事务生命周期管理。SqlSession 和从它获取的 Mapper 不跨线程共享，使用结束应关闭会话。

## 最小使用示例

以下示例使用应用自己的 `example.User` 和 `example.UserMapper`，类应放在应用的源码目录中。`User` 需要无参构造方法、`Long id`、`String name`、`Integer age` 字段以及对应 getter/setter。

```java
package example;

public interface UserMapper {
    User find(Long id);
    int insert(User user);
}
```

先在 MySQL 中准备数据库和表：

```sql
CREATE TABLE users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50),
    age INT
);
```

在应用的 `src/main/resources/mapper/UserMapper.xml` 中配置：

```xml
<mapper namespace="example.UserMapper">
    <select id="find" resultType="example.User">
        SELECT id, name, age FROM users WHERE id = #{id}
    </select>
    <insert id="insert" useGeneratedKeys="true" keyProperty="id">
        INSERT INTO users(name, age) VALUES (#{name}, #{age})
    </insert>
</mapper>
```

`namespace` 必须是可加载的 Mapper 接口全名，语句 `id` 对应方法名。不支持以同一个语句 ID 区分重载方法。XML 查询的 `resultType` 使用 Java 类全名；列表查询填写元素类型。

创建 `src/main/resources/tinybatis-config.xml`：

```xml
<configuration>
    <dataSource>
        <property name="url" value="jdbc:mysql://localhost:3306/tiny_batis"/>
        <property name="username" value="your_user"/>
        <property name="password" value="your_password"/>
        <!-- 可选：不配置时交给 JDBC 自动发现驱动 -->
        <property name="driver" value="com.mysql.cj.jdbc.Driver"/>
    </dataSource>
    <mappers>
        <mapper resource="mapper/UserMapper.xml"/>
    </mappers>
</configuration>
```

Mapper 资源路径相对于 classpath，不加 `classpath:` 前缀。XML 中 URL 的 `&` 写为 `&amp;`。当前配置解析要求 URL 和用户名非空，密码可为空；尚未支持配置占位符和连接池。

```java
import java.io.InputStream;
import org.batis.session.*;
import example.User;
import example.UserMapper;

// 位于应用方法内部；调用方负责关闭传入 Builder 的流。
SqlSessionFactory factory;
try (InputStream input = UserMapper.class.getResourceAsStream("/tinybatis-config.xml")) {
    factory = new SqlSessionFactoryBuilder().build(input);
}

try (SqlSession session = factory.openSession()) {
    try {
        UserMapper mapper = session.getMapper(UserMapper.class);
        User user = new User();
        user.setName("Alice");
        user.setAge(18);
        int rows = mapper.insert(user); // 影响行数
        Long id = user.getId();         // 数据库生成的主键
        User saved = mapper.find(id);
        session.commit();
    } catch (RuntimeException e) {
        session.rollback();
        throw e;
    }
}
```

不使用 Mapper 代理时，也可以直接使用 `session.selectOne("example.UserMapper.find", id)` 等按语句 ID 调用的 API。无数据库环境时，先阅读并运行 [GeneratedKeysTest](src/test/java/org/batis/session/GeneratedKeysTest.java) 和 [XMLDataSourceTest](src/test/java/org/batis/builder/xml/XMLDataSourceTest.java)，它们自建 H2 数据库。

## 参数、动态 SQL 与结果约定

- 单个简单值可直接作为参数；JavaBean 通过属性读取，Map 通过键读取。多个参数推荐显式使用 `@Param("name")`，不依赖编译器保存参数名。
- `#{name}` 生成 `?` 并通过 PreparedStatement 绑定；不提供 `${}` 字符串替换或完整 OGNL。
- `if` 支持有限的比较表达式与 `and/or`，不是任意 Java 表达式。`where` 清理开头的 AND/OR，`set` 清理尾部逗号，空 set 会报错。
- `foreach` 当前仅支持非空 `List` 的简单元素，使用 `#{item}`；不支持内部嵌套标签、复杂元素属性或 index 参数。
- 自动结果映射按 JDBC 列标签查找目标类声明的字段，名称需匹配；可使用 SQL 别名。不支持自动下划线转驼峰、继承字段和构造器映射。
- SQL NULL 保留为 Java null；映射到基本类型时明确报错。可空字段应使用包装类型。
- `selectOne` 零行返回 null，多行报错；Mapper 基本类型返回值不能接收 null。

动态 SQL 可参考 [LocalMysqlMapper.xml](src/test/resources/mysql/LocalMysqlMapper.xml)，表达式边界可参考 [SimpleExpressionEvaluatorTest](src/test/java/org/batis/scripting/SimpleExpressionEvaluatorTest.java)。

## 事务、缓存与主键

`openSession()` 默认手动事务；写操作需要显式 `commit()`，未提交关闭时回滚。`openSession(true)` 使用自动提交。JDBC 回滚不会撤销 Java 对象上已经回填的 ID，因此对象有 ID 不代表数据已经提交。

一级缓存属于单个执行器/会话。缓存键包含语句 ID、生成后的 SQL 和绑定参数；不同会话不共享。写操作、commit、rollback、close 及 `clearLocalCache()` 清理缓存。缓存结果共享对象引用，修改返回对象可能影响同会话后续命中的结果；外部连接的更新不会主动失效该缓存。

主键回填要求数据库产生生成键，并在 INSERT 上配置 `useGeneratedKeys="true" keyProperty="id"`。当前仅支持原始单 JavaBean 的直接字段，不支持 `@Param` 包装后的 Map、`user.id` 嵌套路径、多行或复合主键。

## 扩展点

Java 配置可注册自定义 TypeHandler 与插件：

```java
Configuration configuration = new Configuration();
configuration.setDataSource(dataSource); // 应用提供 javax.sql.DataSource
configuration.addMapper(UserMapper.class); // 注解 SQL；XML SQL 另用 XMLMapperBuilder 解析
configuration.addInterceptor(new org.batis.plugin.TimingInterceptor());
SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);
```

使用 `configuration.getTypeHandlerRegistry().register(javaType, handler)` 注册处理器。插件实现 `Interceptor`，通过 `invocation.proceed()` 放行；A、B 依次注册后，调用顺序为 B 前置 → A 前置 → 执行器 → A 后置 → B 后置。

当前只拦截 Executor 的 query/update，缓存命中也会经过插件。`SqlInterceptor` 输出 SQL、参数、结果数量和耗时，但会额外生成一次 BoundSql，因此是调用层日志，不是精确的 JDBC 执行次数统计。日志参数目前直接输出，使用时应根据应用数据决定是否启用。暂不支持 XML 插件配置和 StatementHandler 拦截。

## 测试与已知限制

```powershell
# 全部默认测试，不连接 MySQL
mvn -pl TinyBatis test

# 结果映射、类型转换、主键和数据源专项测试
mvn -pl TinyBatis '-Dtest=ResultMappingTest,TypeHandlerTest,GeneratedKeysTest,UnpooledDataSourceTest,XMLDataSourceTest' test

# 本地 MySQL，需预先配置数据库和账号
mvn -pl TinyBatis '-Dtest=LocalMysqlIT' test
```

2026-10-02 使用 JDK 24 验证默认测试：218 个通过，0 失败。该次未运行 MySQL 集成测试。报告在 `target/surefire-reports`；MySQL 环境要求和测试数据操作见 [MySQL 联调说明](src/test/resources/mysql/README.md)。

当前已知边界：

- XML `resultMap` 仍有缺口：`parseResultMaps` 将元素名当作类型名，且查询构建尚未把 `resultMap` 引用关联到 MappedStatement。现有 ResultMappingTest 验证的是 Java 构造的 ResultMap，不能据此认定 XML 配置可用。
- 不支持嵌套映射、延迟加载、二级缓存、批处理、存储过程和完整 MyBatis 插件注解。
- 空参数尚未结合 ParameterMapping 的 javaType/jdbcType 做完整类型绑定，驱动兼容性以实际验证为准。
- Configuration 应在创建会话前完成配置；当前实现没有提供与正式 MyBatis 相同的并发和兼容性保证。

## 源码阅读入口

依次阅读 `session/SqlSessionFactoryBuilder`、`binding/MapperProxy`、`binding/MapperMethod`、`executor/SimpleExecutor`、`executor/statement/PreparedStatementHandler`，然后分别深入 `scripting`、`type`、`transaction` 和 `plugin`。从测试里的一个具体查询跟踪调用链，比一次阅读全部接口更容易理解。
