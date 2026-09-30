# 本地 MySQL 全链路联调

连接配置沿用 `org.batis.JdbcDemo`：本机端口 3306，数据库 `tiny_batis`。
具体配置见同目录 `tinybatis-config.xml`。需要本机 MySQL 已启动、数据库存在。

在项目根目录运行（PowerShell）：

```powershell
$env:JAVA_HOME = 'D:\java\jdk\24'
mvn -o -pl TinyBatis '-Dtest=LocalMysqlIT' test
```

执行入口为 `org.batis.integration.LocalMysqlIT`，以 `IT` 命名，因此普通
`mvn -o -pl TinyBatis test` 不会连接本地 MySQL。

加载与执行链路：

```text
mysql/tinybatis-config.xml
  -> SqlSessionFactoryBuilder / XMLConfigBuilder
  -> mysql/LocalMysqlMapper.xml / XMLMapperBuilder / XMLScriptBuilder
  -> SqlSession / Mapper 代理 / @Param
  -> DynamicSqlSource / if / where / set / foreach
  -> BoundSql / StatementHandler / ParameterHandler
  -> MySQL / ResultSetHandler
```

测试创建专用 InnoDB 表 `tinybatis_integration_user`，保留表结构；每个用例插入
独立 ID 的数据，结束时使用 JDBC 清理本用例数据。原有 `user` 表不被修改。
若强制终止测试进程，清理可能未执行。

四个用例验证：

- 命名参数、中文、null、and/or、动态查询及 foreach 元素分别绑定。
- set 单字段/双字段更新，独立 JDBC 连接核对提交前后数据可见性。
- 更新和 foreach 删除的手动回滚，以及关闭会话回滚。
- 空 set 拒绝更新，foreach 删除提交后的持久化结果。

JUnit 报告位于 `TinyBatis/target/surefire-reports`。
