package org.springframework.aop;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.Before;
import org.junit.Test;
import org.springframework.aop.framework.adapter.AfterReturningAdviceInterceptor;
import org.springframework.aop.framework.adapter.MethodBeforeAdviceInterceptor;
import org.springframework.aop.framework.adapter.ThrowAdviceInterceptor;
import static org.junit.Assert.*;

/** Test adapter contracts independently of proxy reflection and method matching. */
public class AdviceInterceptorTest {
    private final Object target = new Object();
    private final Object[] arguments = {"input"};
    private Method method;
    private List<String> events;

    @Before
    public void setUp() throws Exception {
        method = Object.class.getMethod("equals", Object.class);
        events = new ArrayList<>();
    }

    @Test
    public void shouldRunBeforeAdviceBeforeProceedAndPreserveResult() throws Throwable {
        Object result = new Object();
        MethodBeforeAdviceInterceptor interceptor = new MethodBeforeAdviceInterceptor((m, args, bean) -> {
            assertContext(m, args, bean);
            events.add("before");
        });
        Object actual = interceptor.invoke(invocation(() -> {
            events.add("target");
            return result;
        }));
        assertSame(result, actual);
        assertEquals(Arrays.asList("before", "target"), events);
    }

    @Test
    public void shouldNotProceedIfBeforeAdviceThrows() {
        IllegalStateException failure = new IllegalStateException("before failed");
        MethodBeforeAdviceInterceptor interceptor = new MethodBeforeAdviceInterceptor();
        interceptor.setAdvice((m, args, bean) -> { throw failure; });
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> interceptor.invoke(invocation(() -> {
                    fail("Target must not run when before advice fails");
                    return null;
                }))));
    }

    @Test
    public void shouldPassActualReturnValueAndContextToReturningAdvice() throws Throwable {
        Object result = new Object();
        AfterReturningAdviceInterceptor interceptor = new AfterReturningAdviceInterceptor((value, m, args, bean) -> {
            assertSame(result, value);
            assertContext(m, args, bean);
            events.add("afterReturning");
        });
        assertSame(result, interceptor.invoke(invocation(() -> {
            events.add("target");
            return result;
        })));
        assertEquals(Arrays.asList("target", "afterReturning"), events);
    }

    @Test
    public void shouldNotifyOnNullReturnValue() throws Throwable {
        AfterReturningAdviceInterceptor interceptor = new AfterReturningAdviceInterceptor();
        interceptor.setAdvice((value, m, args, bean) -> {
            assertNull(value);
            events.add("afterReturning");
        });
        assertNull(interceptor.invoke(invocation(() -> null)));
        assertEquals(Arrays.asList("afterReturning"), events);
    }

    @Test
    public void shouldSkipReturningAdviceWhenProceedThrows() {
        IllegalStateException failure = new IllegalStateException("target failed");
        AfterReturningAdviceInterceptor interceptor = new AfterReturningAdviceInterceptor(
                (value, m, args, bean) -> fail("Returning advice must not run on failure"));
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> interceptor.invoke(invocation(() -> { throw failure; }))));
    }

    @Test
    public void shouldNotifyThrowsAdviceAndRethrowSameException() {
        IllegalStateException failure = new IllegalStateException("target failed");
        ThrowAdviceInterceptor interceptor = new ThrowAdviceInterceptor();
        interceptor.setAdvice((error, m, args, bean) -> {
            assertSame(failure, error);
            assertContext(m, args, bean);
            events.add("throws");
        });
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> interceptor.invoke(invocation(() -> {
                    events.add("target");
                    throw failure;
                }))));
        assertEquals(Arrays.asList("target", "throws"), events);
    }

    @Test
    public void shouldSkipThrowsAdviceOnNormalReturn() throws Throwable {
        Object result = new Object();
        ThrowAdviceInterceptor interceptor = new ThrowAdviceInterceptor();
        interceptor.setAdvice((error, m, args, bean) -> fail("No exception notification on success"));
        assertSame(result, interceptor.invoke(invocation(() -> result)));
    }

    private void assertContext(Method actualMethod, Object[] actualArguments, Object actualTarget) {
        assertSame(method, actualMethod);
        assertSame(arguments, actualArguments);
        assertSame(target, actualTarget);
    }

    private MethodInvocation invocation(InvocationBody body) {
        return new MethodInvocation() {
            public Object proceed() throws Throwable { return body.call(); }
            public Method getMethod() { return method; }
            public Object[] getArguments() { return arguments; }
            public Object getThis() { return target; }
            public AccessibleObject getStaticPart() { return method; }
        };
    }

    private interface InvocationBody {
        Object call() throws Throwable;
    }
}