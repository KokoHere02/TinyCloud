package org.tiny.mq.namesrv;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.tiny.mq.namesrv.config.NameServerConfig;
import org.tiny.mq.namesrv.handle.NameServerHandler;
import org.tiny.mq.namesrv.processor.NameServerProcessor;
import org.tiny.mq.namesrv.route.RouteManager;
import org.tiny.mq.remoting.transport.RemotingServer;

/** 组装 NameServer 的网络服务、请求处理和过期路由扫描。 */
public class NameServerApplication implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(NameServerApplication.class.getName());
    private static final int DEFAULT_PORT = 8000;

    private final NameServerConfig config;
    private final RouteManager routeManager;
    private final ThreadPoolExecutor executor;
    private final ScheduledExecutorService scanner;
    private final RemotingServer server;
    private boolean started;
    private boolean closed;

    public NameServerApplication(int port, NameServerConfig config) {
        if (port < 0 || port > 65535) throw new IllegalArgumentException("端口不合法");
        this.config = java.util.Objects.requireNonNull(config, "config");
        this.routeManager = new RouteManager(config);
        NameServerProcessor processor = new NameServerProcessor(routeManager);
        int workers = Math.clamp(Runtime.getRuntime().availableProcessors(), 2, 16);
        this.executor = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1024), new ThreadPoolExecutor.AbortPolicy());
        this.scanner = Executors.newSingleThreadScheduledExecutor();
        this.server = new RemotingServer(port, () -> new NameServerHandler(processor, executor));
    }

    public synchronized void start() throws Exception {
        if (started || closed) throw new IllegalStateException("NameServer 不能重复启动");
        try {
            server.start();
            long interval = config.getScanIntervalMillis();
            scanner.scheduleWithFixedDelay(() -> {
                try {
                    routeManager.removeExpiredBrokers();
                    routeManager.removeExpiredConsumers();
                } catch (RuntimeException e) { LOGGER.log(Level.SEVERE, "清理过期注册记录失败", e); }
            }, interval, interval, TimeUnit.MILLISECONDS);
            started = true;
        } catch (Exception e) {
            try { close(); } catch (Exception closeError) { e.addSuppressed(closeError); }
            throw e;
        }
    }

    public int getLocalPort() { return server.getLocalPort(); }

    public void awaitShutdown() throws InterruptedException { server.awaitShutdown(); }

    @Override
    public synchronized void close() throws Exception {
        if (closed) return;
        closed = true;
        boolean interrupted = false;
        try {
            server.stopAccepting();
            scanner.shutdownNow();
            executor.shutdown();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) executor.shutdownNow();
            } catch (InterruptedException e) {
                interrupted = true;
                executor.shutdownNow();
            }
        } finally {
            try { server.close(); }
            finally { if (interrupted) Thread.currentThread().interrupt(); }
        }
    }

    public static void main(String[] args) throws Exception {
        NameServerApplication application = new NameServerApplication(DEFAULT_PORT, new NameServerConfig());
        Thread hook = new Thread(() -> {
            try { application.close(); }
            catch (Exception e) { LOGGER.log(Level.SEVERE, "NameServer 关闭失败", e); }
        }, "namesrv-shutdown");
        boolean hookAdded = false;
        try {
            application.start();
            Runtime.getRuntime().addShutdownHook(hook);
            hookAdded = true;
            LOGGER.info("NameServer 已启动，端口: " + application.getLocalPort());
            application.awaitShutdown();
        } finally {
            try { application.close(); }
            finally {
                if (hookAdded) {
                    try { Runtime.getRuntime().removeShutdownHook(hook); }
                    catch (IllegalStateException ignored) { /* JVM 正在关闭 */ }
                }
            }
        }
    }
}
