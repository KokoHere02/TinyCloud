package org.tiny.mq.broker.config;

import java.nio.file.Path;

/**
 * @author hch
 * @date 2026/11/15
 */
public class BrokerConfig {

	private String brokerName = "broker-a";
	private int listenPort = 9876;

	private String advertisedAddress = "127.0.0.1:9876";
	private String nameServerHost = "127.0.0.1";
	private int nameServerPort = 8000;
	private long requestTimeoutMillis = 3000;
	private long heartbeatIntervalMillis = 10_000;
	private long retryIntervalMillis = 3000;

	private Path dataDir;

	public Path getDataDir() {
		return dataDir;
	}

	public void setDataDir(Path dataDir) {
		this.dataDir = dataDir;
	}

	public String getBrokerName() {
		return brokerName;
	}

	public void setBrokerName(String brokerName) {
		this.brokerName = brokerName;
	}

	public int getListenPort() {
		return listenPort;
	}

	public void setListenPort(int listenPort) {
		this.listenPort = listenPort;
	}

	public String getAdvertisedAddress() {
		return advertisedAddress;
	}

	public void setAdvertisedAddress(String advertisedAddress) {
		this.advertisedAddress = advertisedAddress;
	}

	public String getNameServerHost() {
		return nameServerHost;
	}

	public void setNameServerHost(String nameServerHost) {
		this.nameServerHost = nameServerHost;
	}

	public int getNameServerPort() {
		return nameServerPort;
	}

	public void setNameServerPort(int nameServerPort) {
		this.nameServerPort = nameServerPort;
	}

	public long getRequestTimeoutMillis() {
		return requestTimeoutMillis;
	}

	public void setRequestTimeoutMillis(long requestTimeoutMillis) {
		this.requestTimeoutMillis = requestTimeoutMillis;
	}

	public long getHeartbeatIntervalMillis() {
		return heartbeatIntervalMillis;
	}

	public void setHeartbeatIntervalMillis(long heartbeatIntervalMillis) {
		this.heartbeatIntervalMillis = heartbeatIntervalMillis;
	}

	public long getRetryIntervalMillis() {
		return retryIntervalMillis;
	}

	public void setRetryIntervalMillis(long retryIntervalMillis) {
		this.retryIntervalMillis = retryIntervalMillis;
	}

}