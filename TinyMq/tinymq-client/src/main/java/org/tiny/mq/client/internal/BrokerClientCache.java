package org.tiny.mq.client.internal;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.remoting.transport.RemotingConnectionException;

/** 同一地址共享连接，请求失败后由下一次调用重连。 */
public final class BrokerClientCache implements AutoCloseable {
	private final long timeoutMillis;
	private final Map<String, BrokerClient> clients = new HashMap<>();
	private boolean closed;

	public BrokerClientCache(long timeoutMillis) {
		this.timeoutMillis = timeoutMillis;
	}

	public RemotingCommand request(String address, int code, Object body) throws Exception {
		BrokerClient client = getOrConnect(address);
		try {
			return client.request(code, body);
		} catch (RemotingConnectionException | TimeoutException e) {
			boolean removed;
			synchronized (this) {
				removed = clients.remove(address, client);
			}
			if (removed) {
				try {client.close();} catch (Exception closeError) {e.addSuppressed(closeError);}
			}
			throw e;
		}
	}

	private synchronized BrokerClient getOrConnect(String address) throws Exception {
		if (closed) throw new IllegalStateException("Broker 连接已关闭");
		BrokerClient existing = clients.get(address);
		if (existing != null) return existing;
		URI uri = URI.create("tcp://" + address);
		if (uri.getHost() == null || uri.getPort() < 1 || uri.getPort() > 65535
			|| uri.getUserInfo() != null || !uri.getRawPath().isEmpty()
			|| uri.getQuery() != null || uri.getFragment() != null) {
			throw new IllegalArgumentException("Broker 地址不合法：" + address);
		}
		BrokerClient client = new BrokerClient(uri.getHost(), uri.getPort(), timeoutMillis);
		try {
			client.start();
		} catch (Exception e) {
			try {client.close();} catch (Exception closeError) {e.addSuppressed(closeError);}
			throw e;
		}
		clients.put(address, client);
		return client;
	}

	@Override
	public synchronized void close() throws Exception {
		closed = true;
		Exception failure = null;
		for (BrokerClient client : clients.values()) {
			try {client.close();} catch (Exception e) {
				if (failure == null) failure = e;
				else failure.addSuppressed(e);
			}
		}
		clients.clear();
		if (failure != null) throw failure;
	}

}
