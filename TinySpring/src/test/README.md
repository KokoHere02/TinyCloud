# 测试目录约定

测试使用 JUnit 4。测试类统一以 `Test` 结尾，包名对应被测功能；供测试使用的 Bean、事件和监听器放在 `org.springframework.testfixture`，不与生产类混放。

```text
java/org/springframework/
├── beans/factory/          FactoryBean、作用域、生命周期测试
│   ├── support/           BeanFactory、属性注入测试
│   └── xml/               XML Bean 定义读取测试
├── context/
│   ├── support/           XML 容器、Aware 接口测试
│   └── event/             事件发布与监听测试
├── core/io/               资源加载测试
└── testfixture/
    ├── beans/             辅助 Bean
    └── event/             测试事件和记录收到事件的监听器

resources/
├── beans/                 Bean 定义、工厂、作用域、生命周期配置
├── context/               容器、Aware、事件配置
└── core/io/               资源加载样本
```

XML 中的 `class` 使用辅助类的完整包名，测试通过 `classpath:` 加载对应资源。XML 读取测试使用 `beans/bean-definitions.xml`，容器测试使用 `context/application-context.xml`，避免不同测试的配置相互影响。

事件与生命周期测试主动调用 `close()`，让关闭行为在测试结束前执行，不依赖 JVM 退出时机。

从项目根目录使用 JDK 24 运行：

```powershell
mvn -pl TinySpring clean test
```

只运行事件测试：

```powershell
mvn -pl TinySpring -Dtest=ApplicationEventTest test
```
