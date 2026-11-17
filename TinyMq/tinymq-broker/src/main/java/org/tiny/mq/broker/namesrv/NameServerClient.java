package org.tiny.mq.broker.namesrv;

import java.io.IOException;
import java.util.Objects;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.RequestCode;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.common.protocol.request.BrokerHeartbeatRequest;
import org.tiny.mq.common.protocol.request.RegisterBrokerRequest;
import org.tiny.mq.common.protocol.request.UnRegisterBrokerRequest;
import org.tiny.mq.remoting.codec.JsonCodec;
import org.tiny.mq.remoting.transport.RemotingClient;

/** 管理 Broker 到 NameServer 的单条连接。 */
public class NameServerClient implements AutoCloseable {
    private final String host;
    private final int port;
    private final long timeoutMillis;
    private RemotingClient remotingClient;
    private boolean closed;

    public NameServerClient(String host, int port, long timeoutMillis) {
        if (host == null || host.isBlank() || port < 1 || port > 65535 || timeoutMillis <= 0)
            throw new IllegalArgumentException("NameServer 地址或超时时间不合法");
        this.host = host;
        this.port = port;
        this.timeoutMillis = timeoutMillis;
    }

    public synchronized void connect() throws Exception {
        if (closed) throw new IllegalStateException("NameServerClient 已关闭");
        if (remotingClient != null) return;
        RemotingClient client = new RemotingClient(host, port);
        try {
            client.connect();
            remotingClient = client;
        } catch (Exception e) {
            try { client.close(); } catch (Exception closeError) { e.addSuppressed(closeError); }
            throw e;
        }
    }

    public synchronized void registerBroker(RegisterBrokerRequest request) throws Exception {
        invoke(RequestCode.REGISTER_BROKER, request);
    }
    public synchronized void heartbeat(BrokerHeartbeatRequest request) throws Exception {
        invoke(RequestCode.BROKER_HEARTBEAT, request);
    }
    public synchronized void unregisterBroker(UnRegisterBrokerRequest request) throws Exception {
        invoke(RequestCode.UNREGISTER_BROKER, request);
    }

    private void invoke(int requestCode, Object body) throws Exception {
        if (closed || remotingClient == null) throw new IllegalStateException("尚未连接 NameServer");
        Objects.requireNonNull(body, "body");
        RemotingCommand response = remotingClient.invokeSync(requestCode, JsonCodec.encode(body), timeoutMillis);
        if (response == null || response.getCode() == null) throw new IOException("NameServer 响应缺少状态码");
        if (response.getCode() != ResponseCode.SUCCESS) {
            throw NameServerException.fromResponse(response);
        }
    }

    public synchronized void disconnect() throws Exception {
        RemotingClient old = remotingClient;
        remotingClient = null;
        if (old != null) old.close();
    }
    @Override public synchronized void close() throws Exception {
        if (closed) return;
        closed = true;
        disconnect();
    }
}
