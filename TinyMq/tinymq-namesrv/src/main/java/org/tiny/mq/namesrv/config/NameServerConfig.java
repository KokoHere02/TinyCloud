package org.tiny.mq.namesrv.config;

/**
 * @author hch
 * @date 2026/11/14
 */
public class NameServerConfig {

	/** Broker 超过多长时间没有心跳后视为过期 */
	private long brokerHeartbeatTimeoutMillis = 30_000;
	private long consumerHeartbeatTimeoutMillis = 30_000;

	/** 检查过期 Broker 的间隔 */
	private long scanIntervalMillis = 10_000;

	public long getBrokerHeartbeatTimeoutMillis() {
		return brokerHeartbeatTimeoutMillis;
	}

	public void setBrokerHeartbeatTimeoutMillis(long brokerHeartbeatTimeoutMillis) {
		if (brokerHeartbeatTimeoutMillis <= 0 || brokerHeartbeatTimeoutMillis > Long.MAX_VALUE / 1_000_000) {
			throw new IllegalArgumentException("心跳超时时间必须为正且可以转换为纳秒");
		}
		this.brokerHeartbeatTimeoutMillis = brokerHeartbeatTimeoutMillis;
	}

	public long getConsumerHeartbeatTimeoutMillis() {
		return consumerHeartbeatTimeoutMillis;
	}

	public void setConsumerHeartbeatTimeoutMillis(long timeoutMillis) {
		if (timeoutMillis <= 0 || timeoutMillis > Long.MAX_VALUE / 1_000_000)
			throw new IllegalArgumentException("消费者心跳超时时间必须为正且可以转换为纳秒");
		consumerHeartbeatTimeoutMillis = timeoutMillis;
	}

	public long getScanIntervalMillis() {
		return scanIntervalMillis;
	}

	public void setScanIntervalMillis(long scanIntervalMillis) {
		if (scanIntervalMillis <= 0) {
			throw new IllegalArgumentException("扫描间隔必须为正");
		}
		this.scanIntervalMillis = scanIntervalMillis;
	}

}
