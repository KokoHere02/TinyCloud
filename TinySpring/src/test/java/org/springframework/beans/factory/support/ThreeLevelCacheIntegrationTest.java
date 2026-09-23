package org.springframework.beans.factory.support;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.Before;
import org.junit.Test;

import org.springframework.aop.DefaultAdvisorAutoProxyCreator;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.testfixture.beans.CircularClient;
import org.springframework.testfixture.beans.CircularService;
import org.springframework.testfixture.beans.CircularServiceImpl;

import static org.junit.Assert.*;

public class ThreeLevelCacheIntegrationTest {
    private DefaultListableBeanFactory beanFactory;
    private TrackingAutoProxyCreator proxyCreator;
    private AtomicInteger adviceCalls;

    @Before
    public void setUp() {
        beanFactory = new DefaultListableBeanFactory();
        proxyCreator = new TrackingAutoProxyCreator();
        proxyCreator.setBeanFactory(beanFactory);
        beanFactory.addBeanPostProcessor(proxyCreator);
        adviceCalls = new AtomicInteger();
    }

    @Test
    public void shouldResolveCircularDependencyUsingSameRawSingleton() {
        registerService(true);

        CircularService service = beanFactory.getBean("service", CircularService.class);
        CircularClient client = beanFactory.getBean("client", CircularClient.class);

        assertFalse(Proxy.isProxyClass(service.getClass()));
        assertSame(client, service.getClient());
        assertSame(service, client.getService());
        assertSame(service, beanFactory.getBean("service"));
        assertTrue(service.isInitialized());
        assertEquals(1, proxyCreator.earlyCalls);
        assertFalse("早期引用产生时目标尚未初始化", proxyCreator.initializedWhenExposed);
        assertCompletedCaches(service, client);
    }

    @Test
    public void shouldInjectAndPublishSameEarlyProxyWithoutWrappingAgain() {
        registerAdvisor();
        registerService(true);

        CircularService service = beanFactory.getBean("service", CircularService.class);
        CircularClient client = beanFactory.getBean("client", CircularClient.class);

        assertTrue(Proxy.isProxyClass(service.getClass()));
        assertSame(service, client.getService());
        assertSame(service, beanFactory.getBean("service"));
        assertSame(client, service.getClient());
        assertTrue(service.isInitialized());
        assertEquals(1, proxyCreator.earlyCalls);
        assertEquals("提前代理后不应再次包装", 1, proxyCreator.wrapCalls);
        assertFalse(proxyCreator.initializedWhenExposed);
        assertCompletedCaches(service, client);

        assertEquals("hello", client.getService().greet());
        assertEquals("通过循环依赖注入的引用调用也必须经过增强", 1, adviceCalls.get());
        assertEquals("hello", service.greet());
        assertEquals(2, adviceCalls.get());
    }

    @Test
    public void shouldCreateNormalProxyWithoutInvokingEarlyFactoryWhenNoCycleExists() {
        registerAdvisor();
        registerService(false);

        CircularService service = beanFactory.getBean("service", CircularService.class);

        assertTrue(Proxy.isProxyClass(service.getClass()));
        assertTrue(service.isInitialized());
        assertEquals("没有循环依赖就不需要执行早期工厂", 0, proxyCreator.earlyCalls);
        assertEquals(1, proxyCreator.wrapCalls);
        assertSame(service, beanFactory.getBean("service"));
        assertSame(service, beanFactory.singletonObjects.get("service"));
        assertTrue(beanFactory.earlySingletonObjects.isEmpty());
        assertTrue(beanFactory.singletonFactories.isEmpty());
        assertEquals("hello", service.greet());
        assertEquals(1, adviceCalls.get());
    }

    private void registerService(boolean circular) {
        PropertyValues serviceProperties = new PropertyValues();
        if (circular) {
            serviceProperties.addPropertyValue(new PropertyValue("client", new BeanReference("client")));
            PropertyValues clientProperties = new PropertyValues();
            clientProperties.addPropertyValue(new PropertyValue("service", new BeanReference("service")));
            beanFactory.registerBeanDefinition("client", new BeanDefinition(CircularClient.class, clientProperties));
        }
        beanFactory.registerBeanDefinition("service", new BeanDefinition(CircularServiceImpl.class, serviceProperties));
    }

    private void registerAdvisor() {
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        advisor.setExpression("execution(* org.springframework.testfixture.beans.CircularService.greet(..))");
        advisor.setAdvice((MethodInterceptor) invocation -> {
            adviceCalls.incrementAndGet();
            return invocation.proceed();
        });
        beanFactory.registerBeanDefinition("advisor", new BeanDefinition(AspectJExpressionPointcutAdvisor.class));
        beanFactory.addSingleton("advisor", advisor);
    }

    private void assertCompletedCaches(CircularService service, CircularClient client) {
        assertSame(service, beanFactory.singletonObjects.get("service"));
        assertSame(client, beanFactory.singletonObjects.get("client"));
        assertTrue(beanFactory.earlySingletonObjects.isEmpty());
        assertTrue(beanFactory.singletonFactories.isEmpty());
    }

    // 保留真实代理创建逻辑，只记录早期引用和包装发生的时机、次数。
    private static class TrackingAutoProxyCreator extends DefaultAdvisorAutoProxyCreator {
        private int earlyCalls;
        private int wrapCalls;
        private boolean initializedWhenExposed;

        @Override
        public Object getEarlyBeanReference(Object bean, String beanName) {
            if ("service".equals(beanName)) {
                earlyCalls++;
                initializedWhenExposed = ((CircularService) bean).isInitialized();
            }
            return super.getEarlyBeanReference(bean, beanName);
        }

        @Override
        protected Object wrapIfNecessary(Object bean, String beanName) {
            if ("service".equals(beanName)) {
                wrapCalls++;
            }
            return super.wrapIfNecessary(bean, beanName);
        }
    }
}
