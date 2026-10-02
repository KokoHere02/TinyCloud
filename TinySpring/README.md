# TinySpring

TinySpring 是参考 Spring Framework 编写的 IoC / AOP 学习项目，用于理解 Bean 定义、依赖注入、容器生命周期、扩展点和动态代理。它使用 `org.springframework` 包名，但不是官方 Spring 的可替换实现，也不应与官方同名类直接混用。

TinyMVC 依赖本模块获取 Controller 和处理器 Bean；TinyBatis 当前独立运行，尚未提供自动 Mapper 注册和声明式事务整合。

## 环境与运行

- JDK 24、Maven、JUnit 4。
- 容器测试不需要数据库或 Web 服务器。
- CGLIB 3.3.0 在 JDK 24 下需要开放 `java.lang`，本模块 POM 的 Surefire 已配置该参数。

从仓库根目录执行：

```powershell
$env:JAVA_HOME = 'D:\java\jdk\24' # 按本机路径修改
$env:Path = "$env:JAVA_HOME/bin;$env:Path"
mvn -pl TinySpring test
```

依赖已缓存时可加 `-o`。在 IDEA 或独立进程运行涉及 CGLIB 的示例时，VM options 添加：

```text
--add-opens=java.base/java.lang=ALL-UNNAMED
```

## 已实现能力

| 范围 | 内容 |
| --- | --- |
| BeanFactory | BeanDefinition 注册、按名称/类型获取、单例与 prototype |
| XML | bean、property value/ref、初始化/销毁方法、scope、lazyInit |
| ApplicationContext | XML 加载、refresh 流程、单例预实例化、close |
| 依赖注入 | 属性引用、`@Autowired`、`@Qualifier`、`@Value` |
| 扫描 | `@Component`、包扫描、`@Scope` |
| 生命周期 | InitializingBean、DisposableBean、Aware 回调 |
| 扩展点 | BeanFactoryPostProcessor、BeanPostProcessor、实例化感知后处理器 |
| 工厂与转换 | FactoryBean、属性占位符、ConversionService 与自定义转换器 |
| 事件 | 刷新事件、自定义事件、关闭事件和监听器 |
| AOP | JDK/CGLIB 代理、AspectJ 表达式切点、Advisor、Advice 适配与拦截器链 |
| 自动代理 | Bean 后处理器生成代理，已有单例循环依赖及早期引用相关实现和测试 |
| 资源 | classpath、文件、URL 资源加载 |

循环依赖不是完整 Spring 兼容实现。当前已覆盖依赖缺失和初始化异常时清理当前 Bean 的单例缓存；复杂依赖图的级联失效仍不在保证范围内。

## 容器如何工作

```text
ClassPathXmlApplicationContext 构造 → refresh()
    → 创建 DefaultListableBeanFactory
    → 读取 XML / 扫描组件，注册 BeanDefinition
    → 执行 BeanFactoryPostProcessor
    → 注册 BeanPostProcessor
    → 初始化事件广播器、注册监听器
    → 预实例化非延迟单例
    → 发布 ContextRefreshedEvent
```

普通 Bean 创建主线：实例化 → 属性处理/依赖注入 → Aware 与初始化回调、后处理器 → 对外暴露对象。AOP 可以使最终暴露对象成为代理；三级缓存和早期引用用于处理部分单例循环依赖场景。

## 最小 XML 示例

在使用本模块的应用中创建两个类，各自保存为独立 Java 文件：

```java
package example;

public class GreetingService {
    public String greet() {
        return "Hello TinySpring";
    }
}
```

```java
package example;

public class GreetingClient {
    private GreetingService greetingService;

    public void setGreetingService(GreetingService greetingService) {
        this.greetingService = greetingService;
    }

    public String sayHello() {
        return greetingService.greet();
    }
}
```

创建 `src/main/resources/spring.xml`：

```xml
<beans>
    <bean id="greetingService" class="example.GreetingService"/>
    <bean id="greetingClient" class="example.GreetingClient">
        <property name="greetingService" ref="greetingService"/>
    </bean>
</beans>
```

在应用入口加载：

```java
import org.springframework.context.support.ClassPathXmlApplicationContext;
import example.GreetingClient;

// 位于应用方法内部。
ClassPathXmlApplicationContext context =
    new ClassPathXmlApplicationContext("classpath:spring.xml");
try {
    GreetingClient client = context.getBean("greetingClient", GreetingClient.class);
    System.out.println(client.sayHello());
} finally {
    context.close();
}
```

当前 ApplicationContext 没有实现 AutoCloseable，因此使用 try/finally。`classpath:` 前缀不可省略：当前资源加载器会把没有该前缀、又不是 URL 的位置当作文件系统路径。

Bean 类应提供无参构造方法，属性注入提供对应 setter。XML 使用明确的 bean id，不支持官方 Spring XML 的所有元素；这里不需要配置官方 XSD。

## 配置与扩展用法

### 扫描和注入

```xml
<beans>
    <component-scan base-package="example"/>
</beans>
```

在类上使用本项目的 `org.springframework.stereotype.Component`。扫描器会注册自动注入后处理器；也可以在 XML 中显式注册 `AutowiredAnnotationBeanPostProcessor`。

字段上的 `@Autowired` 按类型查找，结合 `@Qualifier("beanName")` 可以指定 Bean。虽然注解标记在字段上，当前赋值通过 BeanUtils 完成，使用示例仍应保留对应 setter；不承诺构造器注入或继承字段注入。

### 作用域与生命周期

```xml
<bean id="worker" class="example.Worker"
      scope="prototype" init-method="start"/>
<bean id="resource" class="example.ResourceHolder"
      lazyInit="true" init-method="start" destroy-method="stop"/>
```

属性名是本项目实现的 `lazyInit`，不是官方配置中的 `lazy-init`。默认是单例；prototype 每次获取新对象，其使用后资源释放由调用方负责。可通过 InitializingBean、DisposableBean 实现生命周期回调；BeanFactoryAware 和 ApplicationContextAware 用于获取容器引用。

### 配置占位符与转换

```xml
<bean id="placeholders"
      class="org.springframework.beans.factory.PropertyPlaceholderConfigurer">
    <property name="location" value="classpath:application.properties"/>
</bean>
```

结合 XML 的 `${key}` 或 `@Value` 使用。类型转换通过 ConversionService 扩展，具体注册方式见 [type-conversion.xml](src/test/resources/beans/type-conversion.xml) 和 [TypeConversionTest](src/test/java/org/springframework/beans/factory/convert/TypeConversionTest.java)。这不是完整的 Spring Environment 或 SpEL 实现。

### AOP

自动代理需要注册 `DefaultAdvisorAutoProxyCreator` 和 Advisor。现有可运行配置见 [auto-proxy.xml](src/test/resources/aop/auto-proxy.xml)：

```xml
<bean id="autoProxyCreator"
      class="org.springframework.aop.DefaultAdvisorAutoProxyCreator"/>
<bean id="pointcutAdvisor"
      class="org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor">
    <property name="expression" value="execution(* example.GreetingService.greet(..))"/>
    <property name="advice" ref="timingAdvice"/>
</bean>
```

应用还需定义并注册 `timingAdvice` Bean，可实现 AOP Alliance 的 MethodInterceptor，通过 `invocation.proceed()` 继续调用。支持 Before、AfterReturning、After、Throws、Around 等 Advice 的适配，测试中包含组合顺序和异常路径。

这里的 AspectJ 用于切点表达式匹配，不是编译期织入，也不代表支持完整的 `@Aspect` 自动扫描。调用必须经过容器暴露的代理；对象内部的普通自调用不会自动进入代理链。

### FactoryBean 与事件

FactoryBean 将 Bean 创建逻辑交给工厂，按其 singleton 设置缓存产品。当前不应假设支持官方 `&beanName` 工厂解引用规则。

自定义事件继承 ApplicationEvent，监听器实现 ApplicationListener 并注册为 Bean，使用 `context.publishEvent(event)` 发布。示例见 [ApplicationEventTest](src/test/java/org/springframework/context/event/ApplicationEventTest.java)。

## 测试与当前状态

```powershell
# 全部测试
mvn -pl TinySpring test

# XML、注入与上下文
mvn -pl TinySpring '-Dtest=BeanPropertyInjectionTest,XmlBeanDefinitionReaderTest,ClassPathXmlApplicationContextTest' test

# 三级缓存与循环依赖
mvn -pl TinySpring '-Dtest=DefaultSingletonBeanRegistryTest,ThreeLevelCacheIntegrationTest' test

# AOP
mvn -pl TinySpring '-Dtest=DynamicProxyTest,InterceptorChainTest,DefaultAdvisorAutoProxyCreatorTest' test
```

截至 2026-10-02，修复 Bean 创建失败后的缓存残留问题后，全量 127 个测试通过，0 失败。以下两个原失败用例已通过：

- `BeanPropertyInjectionTest.shouldReportMissingDependencyAndAllowRetryAfterRegistration`
- `XmlBeanDefinitionReaderTest.shouldReportMissingReferencedBeanOnLookup`

修复在单例创建异常路径清除当前 Bean 的一级、二级、三级缓存，同时保留 BeanDefinition，允许补齐依赖后重试。新增 `BeanCreationFailureTest` 覆盖初始化异常、已暴露的二级引用清理及重新创建；注册表测试验证清理不影响其他 Bean。依赖模块 TinyMVC 的 20 个测试也通过。报告保存在 `target/surefire-reports`。

完整测试布局与用例索引见 [测试目录说明](src/test/README.md)。移动或重命名测试后可执行 `clean test` 清理旧 class。

## 范围与限制

- 不提供完整 Spring 注解体系、构造器自动装配、完整集合配置或所有 Bean 作用域。
- 没有实现 Spring 声明式事务、事务传播或 TinyBatis 会话绑定。
- 单例缓存、FactoryBean 缓存及配置修改没有达到正式 Spring 的并发保证，当前主要验证单线程容器初始化和学习示例。
- 单例属性循环依赖已有专项测试，不等于支持构造器循环依赖、prototype 循环依赖及所有代理组合。
- XML 配置、注解和扩展接口以本项目实现及测试为准，不可直接套用任意官方 Spring 示例。

## 源码阅读入口

建议从 `context/support/AbstractApplicationContext.refresh()` 开始，沿 `DefaultListableBeanFactory`、`AbstractBeanFactory.getBean()`、`AbstractAutowireCapableBeanFactory` 追踪一个 Bean 的创建；再阅读 `DefaultSingletonBeanRegistry`、各类 BeanPostProcessor，以及 `aop/framework/ReflectiveMethodInvocation` 的拦截链。
