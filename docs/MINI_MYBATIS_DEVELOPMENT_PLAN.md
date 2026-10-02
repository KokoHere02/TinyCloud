# 从零实现简易 MyBatis：开发顺序与任务清单

这份文档用于指导你实际编写一个教学版 Mini MyBatis。它按照“先实现什么、再实现什么”组织，每个阶段都给出小任务、建议类、验收标准和源码参考。

建议结合 [MyBatis 原理与源码阅读指南](MYBATIS_SOURCE_GUIDE.md) 使用：原理指南回答“官方实现是怎么工作的”，本文回答“自己应该如何一步步造出来”。

文中的类名、接口和行为约定是 **Mini MyBatis 的设计建议**，不要求与官方 API 完全兼容。建议在独立项目中开发，包名使用 `com.example.minimybatis`，把当前官方仓库作为阅读参考。

## 一、先明确最终要做成什么

第一版的目标是让下面这种代码能够工作：

```java
try (SqlSession session = factory.openSession()) {
  UserMapper mapper = session.getMapper(UserMapper.class);
  User user = mapper.selectById(1L);
  List<User> users = mapper.selectByName("Alice");
  int affected = mapper.updateName(1L, "Bob");
  session.commit();
}
```

```java
public interface UserMapper {
  User selectById(@Param("id") Long id);
  List<User> selectByName(@Param("name") String name);
  int updateName(@Param("id") Long id, @Param("name") String name);
}
```

```xml
<mapper namespace="com.example.demo.UserMapper">
  <select id="selectById" resultType="com.example.demo.User">
    select id, name from users where id = #{id}
  </select>
  <select id="selectByName" resultType="com.example.demo.User">
    select id, name from users where name = #{name}
  </select>
  <update id="updateName">
    update users set name = #{name} where id = #{id}
  </update>
</mapper>
```

这里的 `@Param` 是你自己的注解。`users` 表和 `User` 类也是练习项目中的对象。

建议先做以下范围：

| 第一版包含 | 后续再扩展 |
| --- | --- |
| 普通查询、增删改 | 批处理、存储过程、游标 |
| `#{}` 参数绑定 | `${}`、完整 OGNL 表达式 |
| 单对象、`List<T>`、基础标量结果 | 嵌套 resultMap、关联查询、延迟加载 |
| Mapper 接口代理、`@Param` | 默认方法调用、泛型接口继承解析 |
| Mapper XML | 注解 SQL、类路径扫描 |
| 手动提交、回滚和资源关闭 | Spring 集成、连接池实现 |

**做到第 6 阶段，你就有一个可用的第一版。** 第 7～10 阶段用于增加能力，并逐渐理解官方架构为什么会这样设计。

## 二、开发顺序总览

```mermaid
flowchart TD
  A[0. JDBC 基线与测试数据] --> B[1. 按语句 ID 执行固定 SQL]
  B --> C[2. 参数占位符与对象映射]
  C --> D[3. 增删改与事务生命周期]
  D --> E[4. Mapper 动态代理]
  E --> F[5. XML 配置解析]
  F --> G[6. 验收第一个完整版本]
  G --> H[7. 按职责拆分执行组件]
  H --> I[8. 简化动态 SQL]
  I --> J[9. 一级缓存]
  J --> K[10. 插件与选修扩展]
```

这里有两个特意安排的顺序：

- 先用 Java 注册 SQL，再做 XML。这样执行不正确时，不必同时排查 XML 解析。
- 先让会话和事务工作，再做 Mapper 代理。这样代理只负责翻译方法调用，不承担 JDBC 细节。

每个阶段都遵守同一个推进方式：**实现一个完整场景 → 用测试证明它成立 → 再进入下一阶段。** 不必一开始就创建官方仓库里所有接口和类。

## 三、阶段 0：建立 JDBC 基线与练习环境

### 本阶段目标

先证明你能够直接用 JDBC 完成查询、更新和回滚。之后每一层封装都有可对照的底层行为。

### 按顺序完成的小任务

- [ ] 创建独立 Maven 项目，使用熟悉的受支持 JDK，例如 Java 17。
- [ ] 添加 JUnit 5 和 H2 测试依赖；此时不引入真正的 MyBatis 来替你执行 SQL。
- [ ] 建立 `users(id bigint primary key, name varchar(100), age integer)` 测试表。
- [ ] 插入固定的两三行数据，其中至少一行的 `age` 为 `NULL`。
- [ ] 写一个原生 JDBC 测试：PreparedStatement 绑定 ID，查询一行并读取字段。
- [ ] 写一个原生 JDBC 测试：关闭自动提交，更新数据，rollback 后确认数据恢复。
- [ ] 使用 try-with-resources 关闭 Connection、PreparedStatement、ResultSet。

### 建议产物

```text
src/main/java/com/example/minimybatis/   框架代码，暂时可为空
src/test/java/com/example/demo/         User、测试代码
src/test/resources/schema.sql
src/test/resources/data.sql
```

使用 H2 的 DataSource 即可，暂时不实现自己的连接池。每个测试使用隔离的数据库或重置数据；事务测试中使用两个会话时，要确保它们连接到同一个测试数据库。

### 验收标准

- 查询可以得到预期 ID 和名称。
- 回滚后的数据没有改变。
- 测试能够独立重复运行，不依赖上一个测试留下的数据。

## 四、阶段 1：先跑通“语句 ID → JDBC → Map 列表”

### 本阶段目标

不用 Mapper，不用 XML，先让下面的调用工作：

```java
List<Map<String, Object>> rows = session.selectList("user.findAll", null);
```

### 1.1 定义最少的元数据

- [ ] `MappedStatement`：先保存 `id`、固定 SQL、结果模式等必要信息。
- [ ] `Configuration`：保存 DataSource 和 `Map<String, MappedStatement>`。
- [ ] 提供 `addMappedStatement()`、`getMappedStatement()`。
- [ ] 重复注册 ID 或查找不存在的 ID 时，抛出包含 ID 的明确异常。

此阶段可用普通 SQL 字符串；第 2 阶段再引入 `SqlSource` 和 `BoundSql`。

### 1.2 建立会话入口

- [ ] `SqlSessionFactory`：根据 Configuration 创建会话。
- [ ] `DefaultSqlSession`：持有当前会话的 Connection，提供 `selectList()` 和 `close()`。
- [ ] 让 `SqlSession` 继承 `AutoCloseable`，支持 try-with-resources。
- [ ] `selectList()` 根据语句 ID 查找定义，再调用 JDBC 执行。
- [ ] 遍历 ResultSet，使用 `getColumnLabel()` 作为 Map 的键，保留 SQL 列别名。
- [ ] 每次查询关闭 Statement 和 ResultSet，会话关闭时再关闭 Connection。
- [ ] 会话关闭后再次调用查询时，给出明确错误。

为了降低复杂度，可以在打开会话时直接获取连接。延迟获取连接不属于第一版的必要功能。

### 1.3 写第一个框架集成测试

- [ ] 用 Java 代码注册 `user.findAll`。
- [ ] 通过 factory 创建 session，并查询预期的多行数据。
- [ ] 查询空表时返回空列表，不返回 `null`。

### 验收标准

业务测试不再直接调用 JDBC，SQL 能够通过语句 ID 执行，资源能够正确关闭。

源码参考：[DefaultSqlSession](src/main/java/org/apache/ibatis/session/defaults/DefaultSqlSession.java)、[Configuration](src/main/java/org/apache/ibatis/session/Configuration.java)。这一阶段只参考职责，不照搬类中的所有代码。

## 五、阶段 2：实现参数绑定和 Java 对象映射

### 本阶段目标

实现两个方向的转换：

```text
Java 参数 → JDBC 占位符
ResultSet → User / Long / String 等结果
```

### 2.1 先支持 Map 参数和 `#{}`

- [ ] 创建 `ParameterMapping`，先保存 `property`，例如 `id`、`name`。
- [ ] 创建 `BoundSql`，保存处理后的 SQL 和有序的参数映射列表。
- [ ] 创建 `SqlSource` 接口，定义 `getBoundSql(Object parameter)`。
- [ ] 创建固定 SQL 实现，将占位符解析结果保存起来。
- [ ] 实现占位符扫描器，将 `#{name}` 替换为 `?`，同时按出现顺序记录属性名。
- [ ] 按映射列表顺序读取 Map 参数，通过 PreparedStatement 设置参数。
- [ ] 区分“Map 中不存在参数名”和“参数存在但值为 null”。

例如：

```text
原 SQL：where name = #{name} and age > #{age} or name = #{name}
新 SQL：where name = ? and age > ? or name = ?
映射表：[name, age, name]
```

映射表必须使用有序列表。相同参数重复出现也必须重复绑定，不能用 Set 去重。

第一版只支持 `#{property}`。遇到空占位符、未闭合占位符或暂不支持的扩展语法，应明确报错，不要静默生成错误 SQL。

### 2.2 再支持普通对象参数

- [ ] 实现一个小型 `PropertyAccessor`，读取 JavaBean getter。
- [ ] 参数为 Map 时按键取值，为 POJO 时按属性取值。
- [ ] 单个基础类型参数可约定为 SQL 中唯一的数据值；多个不同名称的占位符要求使用 Map 或 POJO。
- [ ] 暂不支持 `user.address.city` 等复杂路径，或将它作为独立小任务补上。
- [ ] 参数缺失、属性不可读时，错误中包含语句 ID 和属性名。

不要同时实现字段直读、getter、数组下标和 Map 嵌套的全部兼容规则。先定义一套清晰、可测的规则。

### 2.3 从 Map 结果推进到 POJO 和标量

- [ ] 给 MappedStatement 增加 `resultType`。
- [ ] 基础标量结果读取第一列，并转换为声明的 Java 类型。
- [ ] POJO 结果通过无参构造器创建对象。
- [ ] 使用列标签查找同名 setter，并设置属性。
- [ ] 先支持 `Long`、`Integer`、`String`、`Boolean` 等常用类型。
- [ ] 明确空值规则：包装类型接收 null；映射到基本类型时可先选择报错。
- [ ] 明确无法匹配的列如何处理；教学版建议先严格报错，也可要求使用 SQL 别名匹配属性。
- [ ] 实现 `selectOne()`：零行返回 null，一行返回对象，多行抛异常。

暂时不必做完整 TypeHandlerRegistry。先用一个转换工具集中处理类型差异，第 7 阶段再抽象处理器。

### 验收标准

- Map 和 POJO 都能作为输入参数。
- 相同属性出现两次时，两个占位符都能正确绑定。
- 单引号等特殊字符作为参数值传入时，SQL 结构不被改变。
- 能返回 `User`、`List<User>` 和 `Long` 类型的 count 结果。
- SQL NULL 不会被悄悄当成数字 0。
- `selectOne()` 的零行、一行、多行行为都有测试。

源码参考：[BoundSql](src/main/java/org/apache/ibatis/mapping/BoundSql.java)、[ParameterMapping](src/main/java/org/apache/ibatis/mapping/ParameterMapping.java)、[DefaultParameterHandler](src/main/java/org/apache/ibatis/scripting/defaults/DefaultParameterHandler.java)。

## 六、阶段 3：实现增删改和事务生命周期

### 本阶段目标

让一次会话中的多条 SQL 共用一个事务，并能可靠提交、回滚和关闭。

### 3.1 增加更新路径

- [ ] 创建 `SqlCommandType`：SELECT、INSERT、UPDATE、DELETE。
- [ ] 给 MappedStatement 保存命令类型。
- [ ] 实现 `session.update(statementId, parameter)`，底层调用 `executeUpdate()`。
- [ ] insert、update、delete 可以先共用该执行入口，返回影响行数。
- [ ] 查询入口与更新入口检查命令类型，避免误调用。

### 3.2 定义连接和事务的所有权

- [ ] 同一个 session 始终使用同一个 Connection。
- [ ] 无参 `openSession()` 默认 `autoCommit=false`。
- [ ] 实现 `commit()` 和 `rollback()`。
- [ ] 非自动提交会话关闭时，先回滚尚未提交的工作，再关闭连接。
- [ ] 即使回滚失败，也在 finally 中尝试关闭连接，并保留有用的异常信息。
- [ ] `close()` 支持重复调用；其他操作在关闭后报错。
- [ ] 查询/更新完成只关闭自己的 Statement 和 ResultSet，不关闭会话连接。

第一版可以暂时不复制官方的 dirty/force 判断，选择更简单的事务约定，并写进自己的 API 文档。不要在每条 UPDATE 后自动提交，否则无法组合多条语句成为一个事务。

### 3.3 完成事务集成测试

- [ ] 更新后 commit，通过另一个会话查询，确认修改可见。
- [ ] 更新后 rollback，通过另一个会话查询，确认数据未改变。
- [ ] 不调用 commit 直接关闭，确认修改未保存。
- [ ] 连续执行两条更新，中途失败后主动 rollback，确认整体恢复。

### 验收标准

提交、回滚、不提交关闭三个路径都成立，异常情况下连接也能被释放。

源码参考：[JdbcTransaction](src/main/java/org/apache/ibatis/transaction/jdbc/JdbcTransaction.java)、[DefaultSqlSessionFactory](src/main/java/org/apache/ibatis/session/defaults/DefaultSqlSessionFactory.java)。

## 七、阶段 4：实现 Mapper 接口代理

### 本阶段目标

把 `session.selectOne("完整语句ID", 参数)` 变为 `mapper.selectById(id)`。

### 4.1 建立接口到语句的约定

- [ ] 约定 `statementId = mapperInterface.getName() + "." + method.getName()`。
- [ ] 增加 `session.getMapper(Class<T>)`。
- [ ] 使用 `Proxy.newProxyInstance()` 创建 JDK 动态代理。
- [ ] `MapperProxy` 实现 InvocationHandler，并持有创建它的 SqlSession。
- [ ] 对 equals、hashCode、toString 单独处理，不把它们当成 SQL 调用。
- [ ] 对暂不支持的 default 方法、重载映射方法给出明确错误。

### 4.2 实现参数名解析

- [ ] 定义运行时保留、作用于方法参数的 `@Param` 注解。
- [ ] 实现 `ParamNameResolver`，将 Java 方法实参转换为执行层使用的参数对象。
- [ ] 单参数无注解时，复用第 2 阶段的对象/基础值规则。
- [ ] 单参数有注解时，包装为相应名称的 Map。
- [ ] 第一版要求多参数全部使用 `@Param`，缺少注解时直接报错。
- [ ] 检查重复参数名，避免后一个值覆盖前一个。

先不要依赖编译器是否保留真实参数名，也不必马上提供 `param1` 等兼容名称。

### 4.3 根据方法定义分派调用

- [ ] SELECT 返回 `List<T>` 时调用 selectList。
- [ ] SELECT 返回单对象或基础标量时调用 selectOne。
- [ ] UPDATE/INSERT/DELETE 第一版只支持返回 int，或 void 并忽略影响行数。
- [ ] 泛型结果元素类型先由 MappedStatement.resultType 提供，不在这里做复杂泛型推导。
- [ ] 对暂不支持的 Set、Optional、分页参数等返回值/参数形式明确报错。
- [ ] null 查询结果无法返回给基本类型时，给出可理解的异常。

可以用一个 `MapperMethod` 类保存方法的语句 ID、参数解析器和返回值类型判断。先实现正确分派，再考虑缓存这些方法元数据。

### 验收标准

同一条 SQL 通过 SqlSession 和 Mapper 两条路径执行，返回相同结果；多个 `@Param` 能正确绑定；Mapper 上的更新操作仍使用所属会话的事务。

源码参考：[MapperProxy](src/main/java/org/apache/ibatis/binding/MapperProxy.java)、[MapperMethod](src/main/java/org/apache/ibatis/binding/MapperMethod.java)、[ParamNameResolver](src/main/java/org/apache/ibatis/reflection/ParamNameResolver.java)。

## 八、阶段 5：将 Java 注册替换为 XML 配置

### 本阶段目标

从 XML 加载与之前 Java 注册完全相同的元数据，执行层不需要知道 SQL 来自哪里。

### 5.1 先只实现 Mapper XML

- [ ] 创建 `XMLMapperBuilder`，读取 mapper 根节点的 namespace。
- [ ] 读取 select、insert、update、delete 子节点。
- [ ] 拼接 namespace 和语句 id。
- [ ] 读取 SQL 文本以及 select 的 resultType。
- [ ] 创建 SqlSource 和 MappedStatement，注册到 Configuration。
- [ ] 检查空 namespace、空 id、重复 ID、未知标签和无法加载的类型。
- [ ] 当前还不支持动态标签时，遇到 `<if>` 等子元素明确报错，不直接 getTextContent 后当成固定 SQL。

第一版使用完整类名作为 resultType，不做类型别名。XML 采用不带 DTD 的简单格式，解析器禁用外部实体和外部 DTD 加载。

### 5.2 再实现总配置文件

建议先采用一个很小的自定义格式：

```xml
<configuration>
  <dataSource driver="org.h2.Driver"
              url="jdbc:h2:mem:mini;DB_CLOSE_DELAY=-1"
              username="sa" password=""/>
  <mappers>
    <mapper resource="mappers/UserMapper.xml"/>
  </mappers>
</configuration>
```

- [ ] 创建 `XMLConfigBuilder`，解析连接配置和 Mapper 资源列表。
- [ ] 使用简单 DataSource 适配器封装 DriverManager，或使用现成 DataSource；不实现连接池。
- [ ] 用 ClassLoader 读取 Mapper 资源，保证打包后也能加载。
- [ ] 创建 `SqlSessionFactoryBuilder.build(InputStream)`，组织整体构建流程。
- [ ] 约定输入流所有权，例如调用者提供的流由调用者关闭，Builder 内部打开的资源由 Builder 关闭。
- [ ] 缺少资源、解析失败时，在异常中保留资源名和根本原因。

### 验收标准

删除测试中手工注册语句的代码，通过 XML 构建工厂后，第 2～4 阶段的查询、更新和代理场景依然通过。

源码参考：[XMLMapperBuilder](src/main/java/org/apache/ibatis/builder/xml/XMLMapperBuilder.java)、[XMLStatementBuilder](src/main/java/org/apache/ibatis/builder/xml/XMLStatementBuilder.java)、[SqlSessionFactoryBuilder](src/main/java/org/apache/ibatis/session/SqlSessionFactoryBuilder.java)。

## 九、阶段 6：验收第一个完整版本

### 本阶段目标

把已有能力整合成一个可以演示、可以继续扩展的版本。这个阶段不增加复杂功能。

### 建议此时形成的核心 API

```java
public interface SqlSession extends AutoCloseable {
  <T> T selectOne(String statementId, Object parameter);
  <T> List<T> selectList(String statementId, Object parameter);
  int update(String statementId, Object parameter);
  <T> T getMapper(Class<T> mapperType);
  void commit();
  void rollback();
  @Override
  void close();
}
```

这是接口草图，泛型返回类型的正确性仍取决于映射配置和调用方，框架需要对不支持的映射做检查。

### 验收清单

- [ ] XML → Configuration → SqlSessionFactory → SqlSession → Mapper 的启动路径可运行。
- [ ] 一个示例 Mapper 覆盖按 ID 查询、列表查询、insert、update、delete。
- [ ] 覆盖零行、一行、多行、null、缺失参数、重复语句 ID 等边界。
- [ ] 覆盖提交、回滚、异常后回滚、不提交关闭。
- [ ] 确认 Statement/ResultSet 在映射失败时也会关闭。
- [ ] 异常包含 statementId，保留原始 cause；避免把数据库密码或完整敏感参数写进错误信息。
- [ ] README 写明当前支持的 SQL、参数类型、返回类型和事务约定。
- [ ] 写明 SqlSession 及其 Mapper 不跨线程共享，工厂初始化后不再随意修改配置。

**完成这里就可以暂停功能开发，先回头跟一次官方查询调用链。** 此时你已经能将大部分核心类与自己的实现对应起来。

## 十、阶段 7：按职责拆分执行组件

### 本阶段目标

将已验证的 JDBC 逻辑从 DefaultSqlSession 中移出，为后续动态 SQL、缓存和插件提供稳定位置。

### 按这个顺序拆，不要一次全部改完

1. **抽出 Executor。** 将 query、update 和事务协调放到 SimpleExecutor；SqlSession 保留面向用户的 API、语句查找和结果数量判断。
2. **抽出 Transaction。** 集中管理 Connection、commit、rollback、close；由 Executor 持有，会话通过执行器管理事务，避免两边各持有独立连接。
3. **抽出 ParameterHandler。** 输入 BoundSql 和参数对象，负责给 PreparedStatement 绑定值。
4. **抽出 ResultSetHandler。** 输入 ResultSet 和结果类型，负责组装结果列表。
5. **抽出 TypeHandler 与注册表。** 将参数设置和结果读取中的类型分支收拢为处理器，先覆盖实际使用的类型。
6. **按需要抽出 StatementHandler。** 如果要学习插件或 SQL 改写，再将创建 Statement、绑定和执行组织为单独组件。

### 重构后的调用关系

```text
MapperProxy
  → SqlSession
    → Executor ──→ Transaction ──→ Connection
      → StatementHandler
        ├─ ParameterHandler → TypeHandler
        └─ ResultSetHandler → TypeHandler / PropertyAccessor
```

资源所有权继续保持清晰：Statement/ResultSet 按执行关闭，Connection 按会话/事务关闭。每抽出一层就运行已有测试，确认对外行为没有改变。

### 验收标准

旧测试全部通过；SqlSession 不再包含完整 JDBC 执行细节；以后加入自定义类型转换时，不必修改查询和更新主流程。

源码参考：[SimpleExecutor](src/main/java/org/apache/ibatis/executor/SimpleExecutor.java)、[PreparedStatementHandler](src/main/java/org/apache/ibatis/executor/statement/PreparedStatementHandler.java)、[TypeHandler](src/main/java/org/apache/ibatis/type/TypeHandler.java)。

## 十一、阶段 8：实现一个受限的动态 SQL 子集

### 本阶段目标

支持 `<if>`、`<where>`，再扩展 `<set>` 和 `<foreach>`。暂不追求完整 MyBatis 表达式语法。

### 8.1 建立 SQL 节点结构

- [ ] `SqlNode`：定义 `apply(DynamicContext context)`。
- [ ] `DynamicContext`：保存参数、输出 SQL、按序收集的参数映射及必要绑定值。
- [ ] `TextSqlNode`：输出普通 SQL 片段，并处理片段内的 `#{}`。
- [ ] `MixedSqlNode`：依次处理子节点。
- [ ] `DynamicSqlSource`：每次调用创建独立上下文，执行节点树，返回 BoundSql。
- [ ] XML 解析时保留文本和标签的先后顺序，不提前丢弃动态结构。

节点树可在启动时建立并复用；执行上下文必须按调用创建，不能把上一次参数保存在共享节点对象上。

### 8.2 先支持 if 和 where

- [ ] 先只支持类似 `name != null` 的简单表达式，定义清楚语法范围。
- [ ] 不认识的表达式直接报错，不假装兼容 OGNL。
- [ ] if 条件成立时才输出内部 SQL 和参数映射。
- [ ] where 内容为空时不输出 WHERE。
- [ ] where 内容非空时，按词边界去掉开头的 AND/OR，再添加 WHERE。
- [ ] 保证相邻 SQL 片段之间的空格，避免拼出 `userswhere`。

验收例子：同一个查询在 name 为 null 和非 null 时，SQL 和参数映射数量都正确。

### 8.3 再支持 set 和 foreach

- [ ] set 去掉末尾逗号；内容为空时拒绝执行无有效赋值的更新。
- [ ] foreach 遍历集合，并处理 open、separator、close。
- [ ] 每次迭代的参数必须保存为独立绑定值，或分配唯一名称。
- [ ] 定义空集合行为，建议第一版明确报错；不要简单删除过滤条件而扩大查询/更新范围。
- [ ] 暂不支持嵌套循环时，遇到嵌套结构明确报错。

例如集合 `[10, 20]` 应生成 `id in (?, ?)`，实际绑定 `[10, 20]`。不能只保存两份 `item` 属性名，最后从同一个已被覆盖的上下文读取两次 20。

### 验收标准

固定 SQL 原有测试继续通过；动态条件每次变化时不会残留旧 SQL 或旧参数；foreach 绑定顺序正确，空集合行为明确。

源码参考：[SqlNode](src/main/java/org/apache/ibatis/scripting/xmltags/SqlNode.java)、[DynamicSqlSource](src/main/java/org/apache/ibatis/scripting/xmltags/DynamicSqlSource.java)、[ForEachSqlNode](src/main/java/org/apache/ibatis/scripting/xmltags/ForEachSqlNode.java)。

## 十二、阶段 9：增加一级缓存

### 本阶段目标

同一个会话中，相同查询在未失效时可以复用结果。

### 按顺序完成的小任务

- [ ] 在 Executor 内增加本地查询结果缓存。
- [ ] 先生成 BoundSql、解析有序参数值，再创建 CacheKey。
- [ ] CacheKey 至少包含 statementId、最终 SQL 和有序绑定值；以后加入分页时也必须加入分页信息。
- [ ] 使用结构化的 equals/hashCode，不能只拼接字符串或只比较一个哈希整数。
- [ ] 不把整个可变参数 Map 直接当成键；对第一版不支持的可变值类型明确限制或制作快照。
- [ ] 查询命中时跳过 JDBC，未命中时执行并缓存结果；空列表也可以缓存。
- [ ] 任意增删改执行前清理会话缓存。
- [ ] commit、rollback、close 时清理缓存。
- [ ] 提供 `clearCache()`。
- [ ] 明确缓存结果是否共享对象引用；第一版可以共享，并在文档中说明。

### 验收标准

- 同会话连续查询相同参数，通过 JDBC 执行计数确认只执行一次。
- 不同参数或不同动态 SQL 不会错误命中。
- 查询后更新，再查询时能够得到更新后的数据。
- 不同会话之间不共享一级缓存。

这里测试的是“是否真的跳过 JDBC”，仅断言两次结果相等不能证明缓存工作。

源码参考：[BaseExecutor](src/main/java/org/apache/ibatis/executor/BaseExecutor.java)、[CacheKey](src/main/java/org/apache/ibatis/cache/CacheKey.java)。

## 十三、阶段 10：插件与选修扩展

### 10.1 优先实现一个最小插件机制

- [ ] 先只允许拦截 Executor 接口上的 query/update。
- [ ] 定义 `Invocation`，保存目标、方法、参数，并提供 proceed。
- [ ] 定义 `Interceptor`，使用 JDK Proxy 包装执行器。
- [ ] 多个插件按注册顺序逐层包装，并记录清楚调用顺序。
- [ ] 写一个统计执行次数/耗时的插件，验证正常返回和异常传播。
- [ ] 再考虑扩展到 StatementHandler 等对象。

第一版不必立刻实现 `@Intercepts` 和 `@Signature` 注解解析，可以先用明确的接口方法匹配规则。

源码参考：[Plugin](src/main/java/org/apache/ibatis/plugin/Plugin.java)、[InterceptorChain](src/main/java/org/apache/ibatis/plugin/InterceptorChain.java)。

### 10.2 根据学习目标选择后续方向

| 扩展方向 | 建议拆分的小步骤 | 前置条件 |
| --- | --- | --- |
| 主键回填 | 启用 generated keys → 读取主键 → 写回参数属性 | 增删改、属性访问 |
| 简单 resultMap | 显式 column/property → 类型指定 → 构造器映射 | 基础结果映射 |
| 注解 SQL | 定义注解 → 解析为已有 MappedStatement → 复用执行链 | Mapper 代理、配置注册 |
| REUSE 执行器 | 按 SQL 管理 Statement → 明确关闭时机 | 执行组件拆分 |
| BATCH 执行器 | addBatch → flush → 批次结果 → 提交/回滚处理 | 稳定事务机制 |
| 二级缓存 | namespace 缓存 → 事务暂存 → 提交发布/回滚丢弃 → 更新失效 | 一级缓存、事务、执行器包装 |
| 嵌套映射与延迟加载 | 关联元数据 → 对象去重/组合 → 延迟任务与代理 | 成熟结果映射 |
| Spring 整合 | 会话绑定事务 → Mapper 注入 → 生命周期协调 | 核心功能与事务机制稳定 |

二级缓存建议靠后：它不只是把一级缓存 Map 改成 static。你还必须解决事务提交前不可发布结果、回滚后不能留下未提交数据，以及 namespace 之间的失效边界等问题。

## 十四、项目结构如何随阶段增长

这是完成上述阶段后的一种结构，不要求第 0 阶段就创建全部目录和空类。

```text
com.example.minimybatis
├─ session
│  ├─ Configuration
│  ├─ SqlSession / DefaultSqlSession
│  └─ SqlSessionFactory / SqlSessionFactoryBuilder
├─ mapping
│  ├─ MappedStatement / SqlCommandType
│  └─ BoundSql / ParameterMapping
├─ binding
│  └─ MapperProxy / MapperMethod
├─ annotations
│  └─ Param
├─ reflection
│  └─ PropertyAccessor / ParamNameResolver
├─ builder
│  └─ XMLConfigBuilder / XMLMapperBuilder
├─ scripting
│  ├─ SqlSource / StaticSqlSource / DynamicSqlSource
│  └─ SqlNode / DynamicContext / 各种节点实现
├─ executor
│  ├─ Executor / SimpleExecutor
│  ├─ StatementHandler
│  ├─ ParameterHandler
│  └─ ResultSetHandler
├─ transaction
│  └─ Transaction / JdbcTransaction
├─ type
│  └─ TypeHandler / TypeHandlerRegistry
├─ cache
│  └─ CacheKey
└─ plugin
   └─ Interceptor / Invocation / Plugin
```

## 十五、实际动手时可以照着执行的任务批次

每批完成后保留一个可运行状态，再继续下一批；某批较大时可以拆成多个提交。

| 批次 | 本批只解决的问题 | 对应阶段 |
| --- | --- | --- |
| 01 | JDBC 查询与回滚基线 | 0 |
| 02 | Java 注册 SQL，按 ID 返回 Map 列表 | 1 |
| 03 | 解析 `#{}` 并绑定 Map 参数 | 2.1 |
| 04 | POJO 参数、POJO/标量结果、selectOne | 2.2～2.3 |
| 05 | 增删改、提交、回滚、关闭 | 3 |
| 06 | Mapper 动态代理和 @Param | 4 |
| 07 | Mapper XML 和总配置构建 | 5 |
| 08 | 完整示例、错误边界和第一版说明 | 6 |
| 09 | 拆分执行组件，保持行为一致 | 7 |
| 10 | if/where，再做 set/foreach | 8 |
| 11 | 一级缓存及失效验证 | 9 |
| 12 | 最小插件及任选扩展 | 10 |

开始写代码时，只需要先完成批次 01 和 02。你的第一个里程碑是：**打开一个会话，通过语句 ID 查询数据库，得到结果，并正确释放资源。** 后续的代理、XML、动态 SQL 和缓存，都围绕这条已经验证过的链路逐步增加。
