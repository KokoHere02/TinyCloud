# TinyCloud

TinyCloud 是一个基于 JDK 24 和 Maven 的 Java 学习项目。项目参考 Spring、Spring MVC、Spring Boot 和 MyBatis，实现了从应用启动、Web 请求处理到数据库访问的一套简化框架，也实现了支持多 Broker 收发消息的 TinyMq。

## 已实现功能

| 模块 | 主要功能 |
|---|---|
| TinySpring | 实现 IoC 容器，支持组件扫描、依赖注入、Bean 生命周期、事件发布、AOP 代理和声明式事务。 |
| TinyMVC | 将 HTTP 请求映射到 Controller 方法，完成参数绑定、拦截器调用、响应写出和异常处理。 |
| TinyBatis | 通过 Mapper 代理执行 SQL，支持参数绑定、动态 SQL、查询结果映射和会话管理。 |
| TinyBatisSpring | 将 Mapper 注册为容器中的 Bean，通过 `SqlSessionTemplate` 管理会话，使数据库操作参与 Service 层事务。 |
| TinyBoot | 负责应用启动、配置文件加载、属性绑定和自动配置，支持命令行应用和内嵌 Tomcat 的 Web 应用。 |
| TinyBootWebStarter / TinyBatisSpringBootStarter | 分别整合 Web 与数据访问所需的依赖和自动配置，减少启动类中手动注册组件的代码。 |
| TinyMq | 支持 Broker 注册与心跳、Topic 路由查询、消息持久化、多 Broker 投递、消费组成员发现、队列分配和消费位点提交。 |
| TinyExample | 提供可运行的示例，包括 XML/Tomcat Web 应用，以及 TinyBoot 整合 TinyBatis 的事务示例。 |

## 模块如何协作

**Web 请求**

TinyBoot 读取配置并启动内嵌 Tomcat。请求到达后，TinyMVC 的 `DispatcherServlet` 根据路径找到 Controller 方法，绑定参数并调用，再将结果写回响应。处理过程中抛出的异常由异常解析器处理。

**数据库事务**

TinySpring 将 Service 和 Mapper 注入容器。业务代码调用带事务的 Service 方法时，事务代理开启事务，TinyBatis 通过 Mapper 执行 SQL。方法正常结束后提交，发生需要回滚的异常时撤销本次写入。

**消息收发**

Broker 向 NameServer 注册地址和 Topic 的队列信息。Producer 查询路由后选择队列，将消息直接发送给对应的 Broker。Consumer 按组分配队列，从 Broker 拉取消息，处理成功后提交该队列的下一消费位点；处理失败时从已提交位点重试。

## 运行示例

使用 JDK 24，在 IDE 中运行 `org.springframework.exampleboot.TinyBatisBootExample`。示例使用 H2 内存数据库，会执行两次写入：第一次正常提交，能够查到记录；第二次主动抛出异常触发回滚，查询结果为 `null`。运行方式和配置见 [TinyExample](TinyExample/README.md)。

容器和持久层的详细说明见 [TinySpring](TinySpring/README.md) 和 [TinyBatis](TinyBatis/README.md)。
