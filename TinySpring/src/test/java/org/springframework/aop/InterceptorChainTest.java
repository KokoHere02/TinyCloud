package org.springframework.aop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.lang.reflect.Proxy;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.framework.adapter.MethodBeforeAdviceInterceptor;
import org.springframework.aop.framework.adapter.AfterReturningAdviceInterceptor;
import org.springframework.aop.framework.adapter.ThrowAdviceInterceptor;
import org.springframework.testfixture.aop.WorldService;
import org.springframework.testfixture.aop.WorldServiceImpl;
import static org.junit.Assert.*;

/** Run identical chain behavior through both JDK invoke and CGLIB intercept. */
@RunWith(Parameterized.class)
public class InterceptorChainTest {
    @Parameterized.Parameters(name = "{0}")
    public static Object[][] proxyTypes() {
        return new Object[][] {{"JDK", false}, {"CGLIB", true}};
    }

    private final boolean proxyTargetClass;
    private ProxyFactory factory;
    private WorldServiceImpl target;
    private List<String> events;

    public InterceptorChainTest(String name, boolean proxyTargetClass) {
        this.proxyTargetClass = proxyTargetClass;
    }

    @Before
    public void setUp() {
        events = new ArrayList<>();
        target = new WorldServiceImpl();
        target.setName("earth");
        factory = new ProxyFactory();
        factory.setTargetSource(new TargetSource(target));
        factory.setProxyTargetClass(proxyTargetClass);
    }

    @Test
    public void shouldExecuteNestedChainAndPreserveReturnValueOnEveryCall() {
        addAdvisor("getName", invocation -> {
            assertSame(target, invocation.getThis());
            assertEquals("getName", invocation.getMethod().getName());
            events.add("outer-before");
            Object result = invocation.proceed();
            events.add("outer-after");
            return "[" + result + "]";
        });
        addAdvisor("getName", invocation -> {
            events.add("inner-before");
            Object result = invocation.proceed();
            events.add("inner-after");
            return result + "!";
        });
        WorldService proxy = createProxy();
        assertEquals("[earth!]", proxy.getName());
        assertEquals(Arrays.asList("outer-before", "inner-before", "inner-after", "outer-after"), events);

        // Reusing the cached chain must not reuse the previous invocation's position.
        events.clear();
        target.setName("mars");
        assertEquals("[mars!]", proxy.getName());
        assertEquals(Arrays.asList("outer-before", "inner-before", "inner-after", "outer-after"), events);
    }

    @Test
    public void shouldSkipAdvisorForNonMatchingMethod() {
        addAdvisor("explode", invocation -> {
            fail("Advice for explode must not run on getName");
            return null;
        });
        assertEquals("earth", createProxy().getName());
    }

    @Test
    public void shouldSkipAdvisorForNonMatchingClass() {
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        advisor.setExpression("execution(* org.springframework.testfixture.aop.HelloService.*(..))");
        advisor.setAdvice((MethodInterceptor) invocation -> {
            fail("Non-matching class must not enter the chain");
            return null;
        });
        factory.addAdvisor(advisor);
        assertEquals("earth", createProxy().getName());
    }

    @Test
    public void shouldInvokeOriginalTargetWhenNoAdvisorsExist() {
        WorldService proxy = createProxy();
        assertEquals("earth", proxy.getName());
        target.setName("mars");
        assertEquals("mars", proxy.getName());
    }

    @Test
    public void shouldStopRemainingChainWhenInterceptorDoesNotProceed() {
        addAdvisor("getName", invocation -> "cached");
        addAdvisor("getName", invocation -> {
            fail("Remaining interceptors must not run without proceed");
            return invocation.proceed();
        });
        assertEquals("cached", createProxy().getName());
    }

    @Test
    public void shouldComposeBeforeAndReturningAdvice() {
        assertBeforeAndReturningOrder(false);
    }

    @Test
    public void shouldKeepNotificationTimingWhenAdvisorOrderIsReversed() {
        assertBeforeAndReturningOrder(true);
    }

    private void assertBeforeAndReturningOrder(boolean reversed) {
        MethodBeforeAdviceInterceptor before = new MethodBeforeAdviceInterceptor((method, args, bean) -> {
            assertSame(target, bean);
            events.add("before");
        });
        AfterReturningAdviceInterceptor after = new AfterReturningAdviceInterceptor((result, method, args, bean) -> {
            assertSame(target, bean);
            assertEquals("earth", result);
            events.add("afterReturning");
        });
        addAdvisor("getName", reversed ? after : before);
        addAdvisor("getName", reversed ? before : after);
        addAdvisor("getName", invocation -> {
            events.add("target-entry");
            return invocation.proceed();
        });
        assertEquals("earth", createProxy().getName());
        assertEquals(Arrays.asList("before", "target-entry", "afterReturning"), events);
    }

    @Test
    public void shouldComposeThrowsAdviceAndSkipReturningAdviceOnChainFailure() {
        IllegalStateException failure = new IllegalStateException("downstream interceptor failed");
        ThrowAdviceInterceptor throwsInterceptor = new ThrowAdviceInterceptor();
        throwsInterceptor.setAdvice((error, method, args, bean) -> {
            assertSame(failure, error);
            assertSame(target, bean);
            events.add("throws");
        });
        addAdvisor("getName", throwsInterceptor);
        addAdvisor("getName", new AfterReturningAdviceInterceptor(
                (value, method, args, bean) -> fail("Returning advice must not run on failure")));
        addAdvisor("getName", invocation -> { throw failure; });

        WorldService proxy = createProxy();
        assertSame(failure, assertThrows(IllegalStateException.class, proxy::getName));
        assertEquals(Arrays.asList("throws"), events);
    }
    private void addAdvisor(String methodName, MethodInterceptor interceptor) {
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        // Match methods on both the interface (JDK) and implementation (CGLIB).
        advisor.setExpression("execution(* org.springframework.testfixture.aop.*." + methodName + "(..))");
        advisor.setAdvice(interceptor);
        factory.addAdvisor(advisor);
    }

    private WorldService createProxy() {
        WorldService proxy = (WorldService) factory.getProxy();
        if (proxyTargetClass) {
            assertTrue(proxy instanceof WorldServiceImpl);
            assertNotEquals(WorldServiceImpl.class, proxy.getClass());
        } else {
            assertTrue(Proxy.isProxyClass(proxy.getClass()));
        }
        assertNotSame(target, proxy);
        return proxy;
    }
}