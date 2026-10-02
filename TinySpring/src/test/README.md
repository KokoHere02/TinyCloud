# 测试目录约定

测试使用 JUnit 4。测试类统一以 `Test` 结尾，包名对应被测功能；供测试使用的 Bean、事件和监听器放在 `org.springframework.testfixture`，不与生产类混放。

```text
java/org/springframework/
├── aop/                   切点、动态代理、自动代理、代理属性注入测试
├── beans/factory/          FactoryBean、作用域、生命周期、注解与扫描测试
│   ├── convert/           属性类型转换测试
│   ├── support/           BeanFactory、属性注入测试
│   └── xml/               XML Bean 定义读取测试
├── context/
│   ├── support/           XML 容器、Aware 接口测试
│   └── event/             事件发布与监听测试
├── core/io/               资源加载测试
└── testfixture/
    ├── aop/               测试服务、拦截器和各种 Advice
    ├── beans/             辅助 Bean
    └── event/             测试事件和记录收到事件的监听器

resources/
├── aop/                   自动代理和代理属性注入配置
├── beans/                 Bean 定义、注解、类型转换配置和 car.properties
├── context/               容器、Aware、事件配置
└── core/io/               资源加载样本
```

XML 中的 `class` 使用辅助类的完整包名，测试通过 `classpath:` 加载对应资源。XML 读取测试使用 `beans/bean-definitions.xml`，容器测试使用 `context/application-context.xml`，避免不同测试的配置相互影响。

事件与生命周期测试主动调用 `close()`，让关闭行为在测试结束前执行，不依赖 JVM 退出时机。

## 用例索引

| 功能 | 测试类 | 主要验证点 |
| --- | --- | --- |
| Bean 注册与查找 | `DefaultListableBeanFactoryTest` | 注册、单例查找、类型查询 |
| 属性注入 | `BeanPropertyInjectionTest` | 普通属性、Bean 引用、重复属性、缺失依赖 |
| XML 解析 | `XmlBeanDefinitionReaderTest` | 定义解析、属性与引用、异常配置 |
| 作用域与工厂 | `PrototypeBeanTest`、`FactoryBeanTest` | 原型实例、工厂产品 |
| 生命周期与容器 | `BeanLifecycleTest`、`AwareInterfaceTest`、`ClassPathXmlApplicationContextTest` | 初始化、销毁、容器感知与加载 |
| 注解与配置 | `AutowiredAnnotationTest`、`ValueAnnotationTest`、`PackageScanTest`、`PropertyPlaceholderConfigurerTest` | 自动注入、配置值、扫描、占位符 |
| 类型转换 | `TypeConversionTest` | 字符串转整数、日期 |
| 切点匹配 | `PointcutExpressionTest` | 类与方法匹配 |
| 动态代理 | `DynamicProxyTest` | JDK / CGLIB、代理工厂、各类 Advice 的调用顺序、Advisor |
| 自动代理 | `DefaultAdvisorAutoProxyCreatorTest` | 自动创建代理、单例一致性、增强顺序、不匹配对象和基础设施对象 |
| 代理属性注入 | `ProxyPropertyInjectionTest` | 代理类型、注入后的属性可读 |
| 事件 | `ApplicationEventTest` | 刷新、自定义、关闭事件 |
| 资源 | `ResourceLoaderTest` | 资源加载与异常场景 |

AOP 辅助类移动时，需要同时更新 Java 导入、XML 的 `class` 和切点表达式中的完整类名。动态代理测试通过断言输出顺序验证现有示例 Advice 的行为，捕获输出后恢复 `System.out`。

三级缓存与循环依赖已有 `DefaultSingletonBeanRegistryTest`、`ThreeLevelCacheIntegrationTest` 等专项测试；AOP 还包含 `InterceptorChainTest`、`AopMethodRegressionTest`、`AdviceInterceptorTest`、`AdviceAutoAdaptationTest` 和 `MultiAspectLifecycleTest`。这些覆盖部分早期引用与代理组合，不代表所有循环依赖场景均受支持。

2026-10-02 修复创建失败后的缓存残留问题后，全量 127 个测试通过。原失败用例 `BeanPropertyInjectionTest.shouldReportMissingDependencyAndAllowRetryAfterRegistration` 和 `XmlBeanDefinitionReaderTest.shouldReportMissingReferencedBeanOnLookup` 均已通过。新增 `BeanCreationFailureTest` 验证初始化失败后已暴露的早期引用被清除、重试创建新实例；注册表测试验证清理不影响其他 Bean。项目能力、使用示例及限制见 [模块 README](../../README.md)。

## 运行方式

从项目根目录使用 JDK 24 运行：

```powershell
$env:JAVA_HOME = 'D:/java/jdk/24'
$env:Path = "$env:JAVA_HOME/bin;$env:Path"
mvn -pl TinySpring clean test "-DargLine=--add-opens=java.base/java.lang=ALL-UNNAMED"
```

`JAVA_HOME` 请按本机路径调整。CGLIB 3.3.0 在 JDK 24 下需要上述模块开放参数。移动或重命名测试后使用 `clean test`，避免旧的测试 class 留在 `target` 中被重复执行。

只运行事件测试：

```powershell
mvn -pl TinySpring "-Dtest=ApplicationEventTest" test
```

只运行 AOP 测试：

```powershell
mvn -pl TinySpring "-Dtest=DynamicProxyTest,PointcutExpressionTest,DefaultAdvisorAutoProxyCreatorTest,ProxyPropertyInjectionTest" "-DargLine=--add-opens=java.base/java.lang=ALL-UNNAMED" test
```
