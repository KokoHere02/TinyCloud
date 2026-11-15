package org.tiny.mq.broker.namesrv;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.tiny.mq.broker.config.BrokerConfig;
import org.tiny.mq.broker.manager.TopicManager;
import org.tiny.mq.common.protocol.request.BrokerHeartbeatRequest;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.TopicRouteInfo;
import org.tiny.mq.common.protocol.request.UnRegisterBrokerRequest;

public class BrokerRegistrationService implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(BrokerRegistrationService.class.getName());
    private enum State { NEW, STARTED, CLOSED }
    private final BrokerConfig config;
    private final NameServerClient client;
    private final String instanceId;
    private final TopicManager topicManager;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicLong topicVersion = new AtomicLong();
    private State state = State.NEW;
    private boolean registered;
    private long publishedVersion = -1;
    private long lastSuccessNanos;
    private long lastFailureNanos;
    private boolean failed;

    public BrokerRegistrationService(BrokerConfig config, NameServerClient client,
            String instanceId, TopicManager topicManager) {
        this.config = Objects.requireNonNull(config, "config");
        this.client = Objects.requireNonNull(client, "client");
        if (instanceId == null || instanceId.isBlank()) throw new IllegalArgumentException("brokerInstanceId 不能为空");
        this.instanceId = instanceId;
        this.topicManager = Objects.requireNonNull(topicManager, "topicManager");
    }

    public synchronized void start() {
        if (state != State.NEW) throw new IllegalStateException("注册服务只能启动一次");
        if (config.getBrokerName() == null || config.getBrokerName().isBlank()
                || config.getAdvertisedAddress() == null || config.getAdvertisedAddress().isBlank()
                || config.getHeartbeatIntervalMillis() <= 0 || config.getRetryIntervalMillis() <= 0
                || config.getHeartbeatIntervalMillis() > Long.MAX_VALUE / 1_000_000
                || config.getRetryIntervalMillis() > Long.MAX_VALUE / 1_000_000)
            throw new IllegalArgumentException("Broker 注册配置不合法");
        state = State.STARTED;
        long interval = Math.min(config.getHeartbeatIntervalMillis(), config.getRetryIntervalMillis());
        scheduler.scheduleWithFixedDelay(this::runSafely, 0, interval, TimeUnit.MILLISECONDS);
    }

    private void runSafely() {
        try { runCycle(); }
        catch (Exception e) {
            registered = false;
            failed = true;
            lastFailureNanos = System.nanoTime();
            if (e instanceof NameServerException response) {
                LOGGER.warning(response.getMessage() + "，将稍后重新注册");
            } else {
                try { client.disconnect(); } catch (Exception closeError) { e.addSuppressed(closeError); }
                LOGGER.log(Level.WARNING, "NameServer 通信或注册失败，将重连并重试", e);
            }
        }
    }

    private void runCycle() throws Exception {
        long now = System.nanoTime();
        if (failed && now - lastFailureNanos < TimeUnit.MILLISECONDS.toNanos(config.getRetryIntervalMillis())) return;
        long version = topicVersion.get();
        boolean needsRegistration = !registered || version != publishedVersion;
        if (needsRegistration) {
            client.connect();
            client.registerBroker(createRegistration());
            publishedVersion = version;
            registered = true;
        } else if (now - lastSuccessNanos >= TimeUnit.MILLISECONDS.toNanos(config.getHeartbeatIntervalMillis())) {
            BrokerHeartbeatRequest request = new BrokerHeartbeatRequest();
            request.setBrokerName(config.getBrokerName());
            request.setBrokerInstanceId(instanceId);
            client.heartbeat(request);
        } else return;
        failed = false;
        lastSuccessNanos = System.nanoTime();
    }

    private RegisterBrokerRequest createRegistration() {
        List<TopicRouteInfo> topics = topicManager.snapshotTopics().stream().map(item -> {
            TopicRouteInfo info = new TopicRouteInfo();
            info.setTopic(item.name());
            info.setQueueCount(item.queueCount());
            return info;
        }).toList();
        RegisterBrokerRequest request = new RegisterBrokerRequest();
        request.setTopics(topics);
        request.setBrokerAddress(config.getAdvertisedAddress());
        request.setBrokerName(config.getBrokerName());
        request.setBrokerInstanceId(instanceId);
        return request;
    }

    public synchronized void onTopicChanged() {
        if (state != State.STARTED) return;
        topicVersion.incrementAndGet();
        scheduler.execute(this::runSafely);
    }

    @Override public void close() throws Exception {
        synchronized (this) {
            if (state == State.CLOSED) return;
            state = State.CLOSED;
            scheduler.shutdownNow();
        }
        boolean interrupted = false;
        try {
            while (!scheduler.isTerminated()) {
                try { scheduler.awaitTermination(1, TimeUnit.SECONDS); }
                catch (InterruptedException e) { interrupted = true; }
            }
            // 响应超时可能意味着注册已成功，因此只要存在连接就尽力注销。
            try { client.unregisterBroker(new UnRegisterBrokerRequest(config.getBrokerName(), instanceId)); }
            catch (Exception e) { LOGGER.log(Level.FINE, "Broker 注销未完成", e); }
        } finally {
            try { client.close(); }
            finally { if (interrupted) Thread.currentThread().interrupt(); }
        }
    }
}
