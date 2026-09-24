package org.springframework.aop;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.framework.adapter.AfterReturningAdviceInterceptor;
import org.springframework.aop.framework.adapter.ThrowAdviceInterceptor;
import org.springframework.testfixture.aop.RegressionService;
import org.springframework.testfixture.aop.RegressionServiceImpl;

import static org.junit.Assert.*;

/** Regression coverage for method cache keys, implementation matching and exception unwrapping. */
@RunWith(Parameterized.class)
public class AopMethodRegressionTest {
    @Parameterized.Parameters(name = "{0}")
    public static Object[][] proxyTypes() {
        return new Object[][] {{"JDK", false}, {"CGLIB", true}};
    }

    private final boolean cglib;
    private ProxyFactory factory;
    private RegressionServiceImpl target;

    public AopMethodRegressionTest(String name, boolean cglib) {
        this.cglib = cglib;
    }

    @Before
    public void setUp() {
        target = new RegressionServiceImpl();
        factory = new ProxyFactory();
        factory.setTargetSource(new TargetSource(target));
        factory.setProxyTargetClass(cglib);
    }

    @Test
    public void shouldKeepOverloadChainsSeparateWhenMatchingMethodIsCalledFirst() throws Exception {
        assertOverloadIsolation(true);
    }

    @Test
    public void shouldKeepOverloadChainsSeparateWhenUnmatchedMethodIsCalledFirst() throws Exception {
        assertOverloadIsolation(false);
    }

    private void assertOverloadIsolation(boolean matchingFirst) throws Exception {
        Class<?> declaringClass = cglib ? RegressionServiceImpl.class : RegressionService.class;
        Method stringMethod = declaringClass.getMethod("convert", String.class);
        Method integerMethod = declaringClass.getMethod("convert", Integer.class);
        // These distinct methods collide when only Method.hashCode() is used as the key.
        assertEquals(stringMethod.hashCode(), integerMethod.hashCode());
        assertNotEquals(stringMethod, integerMethod);

        AtomicInteger calls = new AtomicInteger();
        addAdvisor("RegressionService.convert(java.lang.String)", invocation -> {
            calls.incrementAndGet();
            return "[" + invocation.proceed() + "]";
        });
        RegressionService proxy = proxy();
        for (int i = 0; i < 2; i++) {
            if (matchingFirst) {
                assertEquals("[string:x]", proxy.convert("x"));
                assertEquals("integer:7", proxy.convert(7));
            } else {
                assertEquals("integer:7", proxy.convert(7));
                assertEquals("[string:x]", proxy.convert("x"));
            }
        }
        assertEquals(2, calls.get());
    }

    @Test
    public void shouldMatchImplementationSpecificPointcut() {
        assertMatchingPointcut("RegressionServiceImpl.convert(java.lang.String)");
    }

    @Test
    public void shouldRetainInterfacePointcutMatching() {
        assertMatchingPointcut("RegressionService.convert(java.lang.String)");
    }

    private void assertMatchingPointcut(String expression) {
        AtomicInteger calls = new AtomicInteger();
        addAdvisor(expression, invocation -> {
            calls.incrementAndGet();
            return invocation.proceed();
        });
        RegressionService proxy = proxy();
        assertEquals("string:value", proxy.convert("value"));
        assertEquals("integer:1", proxy.convert(1));
        assertEquals(1, calls.get());
    }

    @Test
    public void shouldResolvePublicMethodInheritedFromSuperclass() {
        AtomicInteger calls = new AtomicInteger();
        addAdvisor("RegressionServiceBase.inherited(..)", invocation -> {
            calls.incrementAndGet();
            return invocation.proceed();
        });
        assertEquals("inherited", proxy().inherited());
        assertEquals(1, calls.get());
    }

    @Test
    public void shouldPropagateOriginalRuntimeExceptionWithoutChain() {
        RegressionService proxy = proxy();
        assertSame(target.getRuntimeFailure(),
                assertThrows(IllegalStateException.class, proxy::failRuntime));
    }

    @Test
    public void shouldPropagateOriginalCheckedExceptionWithoutChain() {
        RegressionService proxy = proxy();
        assertSame(target.getCheckedFailure(),
                assertThrows(IOException.class, proxy::failChecked));
    }

    @Test
    public void shouldExposeOriginalRuntimeExceptionToThrowsAdviceAndCaller() {
        AtomicInteger notifications = addExceptionAdvice(target.getRuntimeFailure());
        RegressionService proxy = proxy();
        assertSame(target.getRuntimeFailure(),
                assertThrows(IllegalStateException.class, proxy::failRuntime));
        assertEquals(1, notifications.get());
    }

    @Test
    public void shouldExposeOriginalCheckedExceptionToThrowsAdviceAndCaller() {
        AtomicInteger notifications = addExceptionAdvice(target.getCheckedFailure());
        RegressionService proxy = proxy();
        assertSame(target.getCheckedFailure(),
                assertThrows(IOException.class, proxy::failChecked));
        assertEquals(1, notifications.get());
    }

    private AtomicInteger addExceptionAdvice(Throwable expected) {
        AtomicInteger notifications = new AtomicInteger();
        ThrowAdviceInterceptor interceptor = new ThrowAdviceInterceptor();
        interceptor.setAdvice((error, method, args, bean) -> {
            assertSame(expected, error);
            assertSame(target, bean);
            notifications.incrementAndGet();
        });
        addAdvisor("RegressionService.fail*(..)", interceptor);
        addAdvisor("RegressionService.fail*(..)", new AfterReturningAdviceInterceptor(
                (result, method, args, bean) -> fail("Returning advice must not run on business failure")));
        return notifications;
    }

    private void addAdvisor(String methodExpression, MethodInterceptor interceptor) {
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        advisor.setExpression("execution(* org.springframework.testfixture.aop." + methodExpression + ")");
        advisor.setAdvice(interceptor);
        factory.addAdvisor(advisor);
    }

    private RegressionService proxy() {
        return (RegressionService) factory.getProxy();
    }
}