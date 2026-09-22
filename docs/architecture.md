# TinyCloud 项目结构说明

![项目结构图](architecture.png)

本说明基于当前工作区源码静态分析。TinyCloud 是 Maven 父工程（packaging=pom），目前仅包含 TinySpring 子模块，使用 Java 24。TinySpring 自己实现了 `org.springframework` 包下的简化 IoC 容器；当前没有 Web、数据库、注册中心等模块。

## 模块职责

| 区域 | 核心类 | 作用 |
| --- | --- | --- |
| 资源访问 `core.io` | DefaultResourceLoader、Resource | 统一读取 classpath、URL 和文件资源 |
| 配置解析 `beans.factory.xml` | XmlBeanDefinitionReader | 解析 XML，将 class、property、scope、生命周期方法保存到 BeanDefinition |
| 定义注册与查找 | DefaultListableBeanFactory | 保存 beanDefinitionMap，支持按名称或类型查找，预实例化非懒加载单例 |
| 对象创建 | AbstractAutowireCapableBeanFactory | 实例化对象、解析引用、注入属性、调用初始化及后处理扩展点 |
| 对象获取 | AbstractBeanFactory | getBean 先查单例，再按定义创建；遇到 FactoryBean 返回其产品 |
| 单例管理 | DefaultSingletonBeanRegistry | 保存单例和销毁回调 |
| 容器编排 `context.support` | AbstractApplicationContext | 组织 refresh、后处理器、事件与关闭流程，将 Bean 查询委托给工厂 |
| 事件 `context.event` | SimpleApplicationEventMulticaster | 按事件类型同步调用监听器 |
| 注解扫描 `context.annotation` | ClassPathBeanDefinitionScanner | 从 @Component 和 @Scope 构建定义，目前实现有缺口 |
| 类型转换 `core.convert` | GenericConversionService | 管理转换器，容器与属性赋值接线尚不完整 |

## 最重要的关系

**ApplicationContext 持有 BeanFactory。** `AbstractRefreshableApplicationContext` 创建并持有 `DefaultListableBeanFactory`；上下文提供统一入口，把 getBean 等操作委托给工厂。两者的实现类不是父子继承关系。

**BeanDefinition 是对象的创建说明，Bean 才是对象本身。** XML Reader 通过 BeanDefinitionRegistry 接口把定义注册到 DefaultListableBeanFactory，后续工厂依据定义创建对象。

**BeanFactory 与 FactoryBean 不同。** 前者管理所有 Bean；后者是用户可实现的一种特殊 Bean，容器通过它的 getObject() 获取产品，并可缓存产品。

**两类后处理器作用于不同阶段。** BeanFactoryPostProcessor 修改定义，例如替换属性占位符；BeanPostProcessor 参与对象初始化前后处理。Aware 用于让对象获得 BeanFactory 或 ApplicationContext 引用。

## 启动与依赖注入

`ClassPathXmlApplicationContext` 构造时调用 refresh，顺序如下：

1. 创建 DefaultListableBeanFactory，加载 XML 并注册 BeanDefinition。
2. 添加 ApplicationContextAwareProcessor。
3. 查找并执行 BeanFactoryPostProcessor。
4. 查找并注册 BeanPostProcessor。
5. 创建事件广播器，获取并注册监听器。
6. 尝试设置 ConversionService，预实例化非懒加载单例。
7. 发布 ContextRefreshedEvent。

注意：第 3～5 步的 getBeansOfType 会触发相关对象的创建，不是所有对象都等到第 6 步才开始实例化。

普通 Bean 的主要路径是：getBean → 查询单例 → 读取定义 → 实例化 → 注入属性 → 初始化 → 登记销毁回调 → 缓存单例。属性若是 BeanReference，会递归 getBean 获取依赖。prototype 对象不会进入单例缓存。实例化感知后处理器还可以提前返回对象或中断属性填充。

close() 先发布 ContextClosedEvent，再执行已登记的单例销毁回调。事件派发在当前线程同步进行。

## 主要继承链

以下箭头均为“子类 → 父类”：

```text
ClassPathXmlApplicationContext
  → AbstractXmlApplicationContext
  → AbstractRefreshableApplicationContext
  → AbstractApplicationContext
  → DefaultResourceLoader

DefaultListableBeanFactory
  → AbstractAutowireCapableBeanFactory
  → AbstractBeanFactory
  → DefaultSingletonBeanRegistry
```

DefaultListableBeanFactory 同时实现 BeanDefinitionRegistry 和 ConfigurableListableBeanFactory。ApplicationContext 接口组合了 ListableBeanFactory、HierarchicalBeanFactory、ResourceLoader、ApplicationEventPublisher 的能力。

## 当前代码边界

这些是阅读源码时发现的实现问题，并非已完成能力；本次只生成文档，没有修改业务代码，也没有执行测试。

- **循环依赖**：虽然声明了三级缓存字段，但 getSingleton 只读一级缓存，创建流程没有提前暴露对象的完整连接，不能据此认定支持循环依赖。
- **类型转换**：containsBean 当前恒为 false，使 refresh 中的 conversionService 自动设置分支无法进入；属性赋值计算了转换结果，却仍传入原 value。DefaultConversionService 构造器也未自动注册默认转换器。
- **初始化后处理**：Before/After 方法内部调用了相反的回调；doCreateBean 没有接收 initializeBean 返回值，会影响返回替代对象的后处理器。
- **组件扫描**：扫描将斜杠形式的包路径继续用于拼接类名；默认 Bean 名判断条件也有问题。扫描只处理 file 协议，未实现 JAR 扫描。虽然有自动注入处理器名称常量，但没有相应实现与注册，不能视为支持 @Autowired。

## 阅读入口与依赖

建议依次阅读 [容器入口](../TinySpring/src/main/java/org/springframework/context/support/ClassPathXmlApplicationContext.java)、[启动编排](../TinySpring/src/main/java/org/springframework/context/support/AbstractApplicationContext.java)、[XML 解析](../TinySpring/src/main/java/org/springframework/beans/factory/xml/XmlBeanDefinitionReader.java)、[定义注册](../TinySpring/src/main/java/org/springframework/beans/factory/support/DefaultListableBeanFactory.java)、[getBean](../TinySpring/src/main/java/org/springframework/beans/factory/AbstractBeanFactory.java)、[对象创建与注入](../TinySpring/src/main/java/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.java)。

依赖包括 dom4j（XML）、Commons BeanUtils（属性赋值）、Commons Lang（字符串与反射工具）、Commons IO、CGLIB，以及测试用 JUnit 4。默认实例化策略为 SimpleInstantiationStrategy；另有 CglibSubclassingInstantiationStrategy，不能因此认定已有完整 AOP。

测试按 beans、context、core/io 分组，辅助对象位于 testfixture；参见[测试目录说明](../TinySpring/src/test/README.md)。

图片由内置 image_gen 生成，[生成提示词](architecture-image-prompt.txt)用于记录图中内容要求；精确关系以本文和源码为准。
