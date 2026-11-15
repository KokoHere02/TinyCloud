package org.tiny.mq.broker;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.tiny.mq.broker.handler.BrokerHandler;
import org.tiny.mq.broker.config.BrokerConfig;
import org.tiny.mq.broker.namesrv.NameServerClient;
import org.tiny.mq.broker.namesrv.BrokerRegistrationService;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.broker.offset.ConsumerOffsetStore;
import org.tiny.mq.broker.offset.FileConsumerOffsetStore;
import org.tiny.mq.broker.processor.BrokerProcessor;
import org.tiny.mq.broker.store.FileMessageStore;
import org.tiny.mq.broker.store.FileTopicMetadataStore;
import org.tiny.mq.remoting.transport.RemotingServer;

public class BrokerApplication {
    private static final Logger LOGGER = Logger.getLogger(BrokerApplication.class.getName());

    public static void main(String[] args) throws Exception {
        Path dataDir = Path.of("data");
        try (BrokerDataLock lock = BrokerDataLock.acquire(dataDir);
            FileMessageStore messageStore = new FileMessageStore(dataDir)) {
            ConsumerOffsetStore offsetStore = new FileConsumerOffsetStore(dataDir);
            TopicManager manager = new TopicManager(messageStore, new FileTopicMetadataStore(dataDir));
            manager.load();
            BrokerConfig config = new BrokerConfig();
            NameServerClient nameServerClient = new NameServerClient(config.getNameServerHost(),
                config.getNameServerPort(), config.getRequestTimeoutMillis());
            BrokerRegistrationService registration = new BrokerRegistrationService(config, nameServerClient,
                UUID.randomUUID().toString(), manager);
            BrokerProcessor processor = new BrokerProcessor(messageStore, offsetStore, manager, registration::onTopicChanged);
            int workers = Math.clamp(Runtime.getRuntime().availableProcessors(), 2, 16);
            ThreadPoolExecutor executor = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1024), new ThreadPoolExecutor.AbortPolicy());
            RemotingServer server = new RemotingServer(config.getListenPort(), () -> new BrokerHandler(processor, executor));
            Shutdown shutdown = new Shutdown(server, executor, messageStore, lock, registration);
            Thread hook = new Thread(() -> {
                try { shutdown.close(); }
                catch (Exception e) { LOGGER.log(Level.SEVERE, "Broker 关闭失败", e); }
            }, "tinymq-shutdown");
            boolean hookAdded = false;
            try {
                server.start();
                registration.start();
                Runtime.getRuntime().addShutdownHook(hook);
                hookAdded = true;
                server.awaitShutdown();
            } finally {
                try { shutdown.close(); }
                finally {
                    if (hookAdded) {
                        try { Runtime.getRuntime().removeShutdownHook(hook); }
                        catch (IllegalStateException ignored) { /* JVM 正在关闭 */ }
                    }
                }
            }
        }
    }

    private static final class Shutdown {
        private final RemotingServer server;
        private final ThreadPoolExecutor executor;
        private final FileMessageStore messageStore;
        private final BrokerDataLock lock;
        private final BrokerRegistrationService registration;
        private boolean closed;
        private Shutdown(RemotingServer server, ThreadPoolExecutor executor,
                FileMessageStore messageStore, BrokerDataLock lock, BrokerRegistrationService registration) {
            this.server = server;
            this.executor = executor;
            this.messageStore = messageStore;
            this.lock = lock;
            this.registration = registration;
        }
        private synchronized void close() throws Exception {
            if (closed) return;
            closed = true;
            boolean interrupted = false;
            // try-with-resources 按声明的相反顺序关闭，并保留后续关闭异常。
            try (AutoCloseable closeLock = lock::close;
                 AutoCloseable closeStore = messageStore::close;
                 AutoCloseable closeServer = server::close;
                 AutoCloseable closeRegistration = registration::close) {
                server.stopAccepting();
                executor.shutdown();
                while (!executor.isTerminated()) {
                    try { executor.awaitTermination(1, TimeUnit.DAYS); }
                    catch (InterruptedException e) { interrupted = true; }
                }
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }
}
