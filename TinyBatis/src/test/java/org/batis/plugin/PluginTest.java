package org.batis.plugin;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.batis.executor.Executor;
import org.batis.mapping.MappedStatement;
import org.junit.Test;

import static org.junit.Assert.*;

public class PluginTest {
    public static class RecordingExecutor implements Executor {
        final List<String> events = new ArrayList<>();
        final List<String> result = List.of("row");
        RuntimeException queryFailure;
        SQLException commitFailure;
        MappedStatement receivedStatement;
        Object receivedParameter;

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> query(MappedStatement statement, Object parameter) {
            events.add("query");
            receivedStatement = statement;
            receivedParameter = parameter;
            if (queryFailure != null) throw queryFailure;
            return (List<T>) result;
        }

        @Override
        public int update(MappedStatement statement, Object parameter) {
            events.add("update");
            return 3;
        }

        @Override
        public void commit(boolean required) throws SQLException {
            events.add("commit:" + required);
            if (commitFailure != null) throw commitFailure;
        }

        @Override public void rollback(boolean required) { events.add("rollback:" + required); }
        @Override public void close(boolean forceRollback) { events.add("close:" + forceRollback); }
        @Override public boolean isClosed() { events.add("isClosed"); return false; }
        @Override public void clearLocalCache() { events.add("clearLocalCache"); }
    }

    @Test
    public void emptyChainReturnsOriginalExecutor() {
        RecordingExecutor target = new RecordingExecutor();
        assertSame(target, new InterceptorChain().pluginAll(target));
    }

    @Test
    public void wrapsWithoutExecutingAndPreservesArgumentsAndResults() {
        RecordingExecutor target = new RecordingExecutor();
        AtomicInteger intercepted = new AtomicInteger();
        Executor proxy = Plugin.wrap(target, invocation -> {
            assertSame(target, invocation.target());
            intercepted.incrementAndGet();
            return invocation.proceed();
        });
        assertNotSame(target, proxy);
        assertTrue(target.events.isEmpty());
        assertEquals(0, intercepted.get());
        MappedStatement statement = new MappedStatement();
        Object parameter = new Object();
        assertSame(target.result, proxy.query(statement, parameter));
        assertSame(statement, target.receivedStatement);
        assertSame(parameter, target.receivedParameter);
        assertEquals(3, proxy.update(statement, parameter));
        assertEquals(2, intercepted.get());
        assertEquals(List.of("query", "update"), target.events);
    }

    @Test
    public void lastRegisteredPluginRunsFirstAndTargetRunsOnce() {
        RecordingExecutor target = new RecordingExecutor();
        InterceptorChain chain = new InterceptorChain();
        chain.addInterceptor(record("A", target.events));
        chain.addInterceptor(record("B", target.events));
        assertSame(target.result, chain.pluginAll(target).query(null, null));
        assertEquals(List.of("B before", "A before", "query", "A after", "B after"), target.events);
    }

    @Test
    public void interceptorCanReturnWithoutCallingTarget() {
        RecordingExecutor target = new RecordingExecutor();
        List<String> replacement = List.of("cached");
        Executor proxy = Plugin.wrap(target, invocation -> replacement);
        assertSame(replacement, proxy.query(null, null));
        assertTrue(target.events.isEmpty());
    }

    @Test
    public void lifecycleMethodsBypassInterceptorsAndReachTarget() throws Exception {
        RecordingExecutor target = new RecordingExecutor();
        Executor proxy = Plugin.wrap(target, invocation -> {
            fail("Lifecycle methods must not be intercepted");
            return null;
        });
        proxy.commit(true);
        proxy.rollback(false);
        proxy.clearLocalCache();
        assertFalse(proxy.isClosed());
        proxy.close(true);
        assertEquals(List.of("commit:true", "rollback:false", "clearLocalCache", "isClosed", "close:true"),
            target.events);
    }

    @Test
    public void nestedProxiesPreserveOriginalExceptionAndRunFinallyBlocks() {
        RecordingExecutor target = new RecordingExecutor();
        target.queryFailure = new IllegalArgumentException("query failed");
        InterceptorChain chain = new InterceptorChain();
        chain.addInterceptor(record("A", target.events));
        chain.addInterceptor(record("B", target.events));
        Executor proxy = chain.pluginAll(target);
        assertSame(target.queryFailure,
            assertThrows(IllegalArgumentException.class, () -> proxy.query(null, null)));
        assertEquals(List.of("B before", "A before", "query", "A after", "B after"), target.events);
    }

    @Test
    public void nonInterceptedMethodPreservesDeclaredCheckedException() {
        RecordingExecutor target = new RecordingExecutor();
        target.commitFailure = new SQLException("commit failed");
        Executor proxy = Plugin.wrap(target, Invocation::proceed);
        assertSame(target.commitFailure, assertThrows(SQLException.class, () -> proxy.commit(true)));
    }

    @Test
    public void timingLogsElapsedDurationOnSuccessAndFailure() {
        RecordingExecutor target = new RecordingExecutor();
        Executor proxy = Plugin.wrap(target, new TimingInterceptor());
        PrintStream previous = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PrintStream captured = new PrintStream(output)) {
            System.setOut(captured);
            long start = System.nanoTime();
            assertSame(target.result, proxy.query(null, null));
            target.queryFailure = new IllegalStateException("failure");
            assertSame(target.queryFailure,
                assertThrows(IllegalStateException.class, () -> proxy.query(null, null)));
            long outerElapsed = System.nanoTime() - start;
            String[] lines = output.toString().strip().split("\\R");
            assertEquals(2, lines.length);
            for (String line : lines) {
                Matcher matcher = Pattern.compile("query took (\\d+) ns").matcher(line);
                assertTrue(line, matcher.matches());
                long elapsed = Long.parseLong(matcher.group(1));
                assertTrue("Must log elapsed time, not the clock reading", elapsed <= outerElapsed);
            }
        } finally {
            System.setOut(previous);
        }
    }

    private static Interceptor record(String name, List<String> events) {
        return invocation -> {
            events.add(name + " before");
            try {
                return invocation.proceed();
            } finally {
                events.add(name + " after");
            }
        };
    }
}
