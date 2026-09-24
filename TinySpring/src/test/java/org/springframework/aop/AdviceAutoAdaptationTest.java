package org.springframework.aop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.testfixture.aop.RegressionService;
import org.springframework.testfixture.aop.RegressionServiceImpl;
import static org.junit.Assert.*;

/** Advisors hold raw Advice; the production chain factory performs adaptation. */
@RunWith(Parameterized.class)
public class AdviceAutoAdaptationTest {
    @Parameterized.Parameters(name = "{0}")
    public static Object[][] proxyTypes() {
        return new Object[][] {{"JDK", false}, {"CGLIB", true}};
    }

    private final boolean cglib;
    private ProxyFactory factory;
    private RegressionServiceImpl target;
    private List<String> events;

    public AdviceAutoAdaptationTest(String name, boolean cglib) {
        this.cglib = cglib;
    }

    @Before
    public void setUp() {
        target = new RegressionServiceImpl();
        events = new ArrayList<>();
        factory = new ProxyFactory();
        factory.setProxyTargetClass(cglib);
        factory.setTargetSource(new TargetSource(target));
    }

    @Test
    public void shouldAdaptRawBeforeAndReturningAdviceAndPreserveResult() {
        addAdvisor("convert(java.lang.String)", (MethodBeforeAdvice) (method, args, bean) -> {
            assertSame(target, bean);
            assertEquals("convert", method.getName());
            assertArrayEquals(new Object[] {"input"}, args);
            events.add("before");
        });
        addAdvisor("convert(java.lang.String)", (AfterReturningAdvice) (result, method, args, bean) -> {
            assertSame(target, bean);
            assertEquals("string:input", result);
            assertArrayEquals(new Object[] {"input"}, args);
            events.add("afterReturning");
        });
        RegressionService proxy = proxy();
        assertEquals("string:input", proxy.convert("input"));
        assertEquals(Arrays.asList("before", "afterReturning"), events);
        events.clear();
        assertEquals("string:input", proxy.convert("input"));
        assertEquals(Arrays.asList("before", "afterReturning"), events);
    }

    @Test
    public void shouldAdaptRawThrowsAdviceAndSkipReturningAdviceOnBusinessFailure() {
        addAdvisor("failRuntime(..)", (MethodThrowsAdvice) (error, method, args, bean) -> {
            assertSame(target.getRuntimeFailure(), error);
            assertSame(target, bean);
            assertEquals("failRuntime", method.getName());
            events.add("throws");
        });
        addAdvisor("failRuntime(..)", (AfterReturningAdvice) (result, method, args, bean) ->
                fail("Returning advice must not run on failure"));
        RegressionService proxy = proxy();
        assertSame(target.getRuntimeFailure(), assertThrows(IllegalStateException.class, proxy::failRuntime));
        assertEquals(Arrays.asList("throws"), events);
    }

    @Test
    public void shouldSkipRawThrowsAdviceOnSuccess() {
        addAdvisor("convert(..)", (MethodThrowsAdvice) (error, method, args, bean) ->
                fail("Throws advice must not run on success"));
        assertEquals("string:value", proxy().convert("value"));
    }

    @Test
    public void shouldPropagateRawBeforeAdviceFailureWithoutRunningRemainingChain() {
        IllegalArgumentException failure = new IllegalArgumentException("before failed");
        addAdvisor("convert(..)", (MethodBeforeAdvice) (method, args, bean) -> { throw failure; });
        addAdvisor("convert(..)", (MethodInterceptor) invocation -> {
            fail("Remaining chain must not run");
            return invocation.proceed();
        });
        RegressionService proxy = proxy();
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> proxy.convert("value")));
    }

    @Test
    public void shouldKeepNativeMethodInterceptorWithoutWrapping() throws Exception {
        MethodInterceptor interceptor = invocation -> "[" + invocation.proceed() + "]";
        addAdvisor("convert(java.lang.String)", interceptor);
        List<Object> chain = factory.getInterceptorsAndDynamicInterceptionAdvice(
                RegressionService.class.getMethod("convert", String.class), target.getClass());
        assertEquals(1, chain.size());
        assertSame(interceptor, chain.get(0));
        assertEquals("[string:value]", proxy().convert("value"));
    }

    @Test
    public void shouldRejectUnsupportedAdviceWithItsTypeInMessage() {
        Advice unsupported = new Advice() {};
        addAdvisor("convert(..)", unsupported);
        RegressionService proxy = proxy();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> proxy.convert("value"));
        assertTrue(error.getMessage().contains("Unsupported advice type"));
        assertTrue(error.getMessage().contains(unsupported.getClass().getName()));
    }

    @Test
    public void shouldRejectNullAdviceClearly() {
        addAdvisor("convert(..)", null);
        RegressionService proxy = proxy();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> proxy.convert("value"));
        assertTrue(error.getMessage().contains("Unsupported advice type: null"));
    }

    @Test
    public void shouldOnlyAdaptAdviceForMatchingMethods() {
        addAdvisor("failRuntime(..)", new Advice() {});
        assertEquals("string:value", proxy().convert("value"));
    }

    private void addAdvisor(String methodExpression, Advice advice) {
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        advisor.setExpression("execution(* org.springframework.testfixture.aop.RegressionService."
                + methodExpression + ")");
        advisor.setAdvice(advice);
        factory.addAdvisor(advisor);
    }

    private RegressionService proxy() {
        return (RegressionService) factory.getProxy();
    }
}