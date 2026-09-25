package org.springframework.aop;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.AbstractRefreshableApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.aop.lifecycle.MultiAspectFixture;
import org.springframework.testfixture.aop.lifecycle.MultiAspectFixture.Client;
import org.springframework.testfixture.aop.lifecycle.MultiAspectFixture.Recorder;
import org.springframework.testfixture.aop.lifecycle.MultiAspectFixture.Service;
import org.springframework.testfixture.aop.lifecycle.MultiAspectFixture.TrackingCreator;
import static org.junit.Assert.*;

/** Both configuration paths use the real refresh/post-processor/close lifecycle. */
@RunWith(Parameterized.class)
public class MultiAspectLifecycleTest {
    @Parameterized.Parameters(name = "{0}")
    public static Object[][] configurations() {
        return new Object[][] {{"XML", true}, {"Code", false}};
    }

    private final boolean xml;
    private AbstractRefreshableApplicationContext context;

    public MultiAspectLifecycleTest(String name, boolean xml) { this.xml = xml; }

    @After
    public void tearDown() {
        closeContext();
    }

    @Test
    public void shouldIntegrateMultipleAdvisorsWithCompleteBeanLifecycle() {
        openContext(false);
        Recorder recorder = context.getBean("recorder", Recorder.class);
        TrackingCreator creator = context.getBean("autoProxyCreator", TrackingCreator.class);

        // Refresh eagerly creates, populates and initializes the service before lookup.
        assertEquals(1, recorder.initializations);
        assertEquals(Arrays.asList("init"), recorder.events);
        assertEquals(0, creator.earlyReferences);
        assertEquals(1, creator.wraps);
        Service service = context.getBean("service", Service.class);
        assertSame(service, context.getBeanFactory().getSingleton("service"));
        assertBusinessBehavior(service, recorder);

        closeContext();
        assertEquals(1, recorder.destructions);
        assertEquals("destroy", recorder.events.get(recorder.events.size() - 1));
    }

    @Test
    public void shouldPublishSameEarlyProxyWithAllAdvisorsForCircularDependency() {
        openContext(true);
        Recorder recorder = context.getBean("recorder", Recorder.class);
        TrackingCreator creator = context.getBean("autoProxyCreator", TrackingCreator.class);
        assertEquals(0, recorder.initializations);
        assertEquals(0, creator.wraps);

        // Both participants are lazy so lookup deterministically starts from service.
        Service service = context.getBean("service", Service.class);
        Client client = context.getBean("client", Client.class);
        assertEquals(1, creator.earlyReferences);
        assertEquals(1, creator.wraps);
        assertSame(service, client.getService());
        assertSame(client, service.getClient());
        assertEquals(1, recorder.initializations);
        assertEquals(Arrays.asList("init"), recorder.events);
        assertBusinessBehavior(client.getService(), recorder);

        closeContext();
        assertEquals(1, recorder.destructions);
        assertEquals("destroy", recorder.events.get(recorder.events.size() - 1));
    }

    private void assertBusinessBehavior(Service service, Recorder recorder) {
        assertTrue(Proxy.isProxyClass(service.getClass()));
        assertSame(service, context.getBean("service"));
        assertSame(context.getBean("client"), service.getClient());
        assertEquals("earth", service.plain());
        assertEquals("Unmatched methods must not trigger advice", Arrays.asList("init"), recorder.events);
        assertEquals(3, context.getBeansOfType(AspectJExpressionPointcutAdvisor.class).size());

        // Before and returning timing is independent of HashMap advisor discovery order.
        assertEquals("earth", service.work());
        assertEquals("earth", service.work());
        assertEquals(Arrays.asList("init", "before", "target", "return:earth",
                "before", "target", "return:earth"), recorder.events);
        assertEquals(1, recorder.initializations);
        assertEquals(0, recorder.destructions);
    }

    private void openContext(boolean circular) {
        if (xml) {
            context = new ClassPathXmlApplicationContext(circular
                    ? "classpath:aop/multi-aspect-circular-lifecycle.xml"
                    : "classpath:aop/multi-aspect-lifecycle.xml");
        } else {
            context = new CodeContext(circular);
            context.refresh();
        }
    }

    private void closeContext() {
        if (context != null) {
            context.close();
            context = null;
        }
    }

    private static class CodeContext extends AbstractRefreshableApplicationContext {
        private final boolean circular;
        CodeContext(boolean circular) { this.circular = circular; }

        @Override
        protected void loadBeanDefinitions(DefaultListableBeanFactory factory) {
            factory.registerBeanDefinition("recorder", new BeanDefinition(Recorder.class));
            factory.registerBeanDefinition("autoProxyCreator", new BeanDefinition(TrackingCreator.class));

            PropertyValues serviceProperties = new PropertyValues();
            serviceProperties.addPropertyValue(new PropertyValue("name", "earth"));
            serviceProperties.addPropertyValue(new PropertyValue("recorder", new BeanReference("recorder")));
            serviceProperties.addPropertyValue(new PropertyValue("client", new BeanReference("client")));
            BeanDefinition service = new BeanDefinition(MultiAspectFixture.ServiceImpl.class, serviceProperties);
            service.setLazyInit(circular);
            factory.registerBeanDefinition("service", service);

            PropertyValues clientProperties = new PropertyValues();
            if (circular) {
                clientProperties.addPropertyValue(new PropertyValue("service", new BeanReference("service")));
            }
            BeanDefinition client = new BeanDefinition(Client.class, clientProperties);
            client.setLazyInit(circular);
            factory.registerBeanDefinition("client", client);

            registerAdvice(factory, "before", MultiAspectFixture.Before.class);
            registerAdvice(factory, "returning", MultiAspectFixture.Returning.class);
            factory.registerBeanDefinition("unmatched", new BeanDefinition(MultiAspectFixture.Unmatched.class));
            registerAdvisor(factory, "beforeAdvisor", "before", "work");
            registerAdvisor(factory, "returningAdvisor", "returning", "work");
            registerAdvisor(factory, "unmatchedAdvisor", "unmatched", "missing");
        }

        private void registerAdvice(DefaultListableBeanFactory factory, String name, Class<?> type) {
            PropertyValues properties = new PropertyValues();
            properties.addPropertyValue(new PropertyValue("recorder", new BeanReference("recorder")));
            factory.registerBeanDefinition(name, new BeanDefinition(type, properties));
        }

        private void registerAdvisor(DefaultListableBeanFactory factory, String name, String advice, String method) {
            PropertyValues properties = new PropertyValues();
            properties.addPropertyValue(new PropertyValue("expression",
                    "execution(* org.springframework.testfixture.aop.lifecycle.MultiAspectFixture.ServiceImpl." + method + "(..))"));
            properties.addPropertyValue(new PropertyValue("advice", new BeanReference(advice)));
            factory.registerBeanDefinition(name, new BeanDefinition(AspectJExpressionPointcutAdvisor.class, properties));
        }
    }
}