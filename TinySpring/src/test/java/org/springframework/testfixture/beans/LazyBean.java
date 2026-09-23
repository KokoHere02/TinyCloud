package org.springframework.testfixture.beans;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/** 用构造、初始化和销毁次数观察懒加载的实际执行时机。 */
public class LazyBean implements InitializingBean, DisposableBean {
    private static int constructionCount;
    private static int initializationCount;
    private static int destructionCount;

    private String name;
    private LazyBean dependency;
    private boolean initialized;

    public LazyBean() {
        constructionCount++;
    }

    public static void resetCounts() {
        constructionCount = 0;
        initializationCount = 0;
        destructionCount = 0;
    }

    public static int getConstructionCount() { return constructionCount; }
    public static int getInitializationCount() { return initializationCount; }
    public static int getDestructionCount() { return destructionCount; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public LazyBean getDependency() { return dependency; }
    public void setDependency(LazyBean dependency) { this.dependency = dependency; }
    public boolean isInitialized() { return initialized; }

    @Override
    public void afterPropertiesSet() {
        initializationCount++;
        initialized = true;
    }

    @Override
    public void destroy() {
        destructionCount++;
    }
}
