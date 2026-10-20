package org.springframework.boot.web.server.tomcat;

import org.apache.catalina.LifecycleException;
import org.apache.catalina.Container;
import org.apache.catalina.Service;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.startup.Tomcat;

import org.springframework.boot.web.server.WebServer;

/**
 * @author hch
 * @date 2026/10/20
 */
public class TomcatWebServer implements WebServer {

	private final Tomcat tomcat;
	private boolean started;
	private boolean stopped;
	private volatile int port = -1;

	public TomcatWebServer(Tomcat tomcat) {
		this.tomcat = tomcat;
	}

	@Override
	public synchronized void start() {
		if (stopped) {
			throw new IllegalStateException("Cannot restart a stopped Tomcat server");
		}
		if (started) {
			return;
		}
		try {
			tomcat.start();
			checkStarted();
			port = tomcat.getConnector().getLocalPort();
			started = true;
		} catch (LifecycleException e) {
			IllegalStateException failure = new IllegalStateException("Failed to start Tomcat", e);
			cleanupAfterFailure(failure);
			throw failure;
		} catch (RuntimeException | Error failure) {
			cleanupAfterFailure(failure);
			throw failure;
		}
	}

	private void checkStarted() {
		if (!tomcat.getServer().getState().isAvailable()) {
			throw new IllegalStateException("Tomcat server failed to start");
		}
		for (Service service : tomcat.getServer().findServices()) {
			for (Connector connector : service.findConnectors()) {
				if (!connector.getState().isAvailable() || connector.getLocalPort() < 1) {
					throw new IllegalStateException("Tomcat connector failed to start on port " + connector.getPort());
				}
			}
		}
		for (Container host : tomcat.getEngine().findChildren()) {
			for (Container context : host.findChildren()) {
				if (!context.getState().isAvailable()) {
					throw new IllegalStateException("Tomcat context failed to start: " + context.getName());
				}
			}
		}
	}

	private void cleanupAfterFailure(Throwable failure) {
		try {
			stop();
		} catch (RuntimeException | Error cleanupFailure) {
			if (failure != cleanupFailure) {
				failure.addSuppressed(cleanupFailure);
			}
		}
	}

	@Override
	public synchronized void stop() {
		if (stopped) {
			return;
		}
		stopped = true;
		Throwable failure = null;
		try {
			tomcat.stop();
		} catch (LifecycleException | RuntimeException | Error stopFailure) {
			failure = stopFailure;
		}
		try {
			tomcat.destroy();
		} catch (LifecycleException | RuntimeException | Error destroyFailure) {
			if (failure == null) {
				failure = destroyFailure;
			} else if (failure != destroyFailure) {
				failure.addSuppressed(destroyFailure);
			}
		}
		if (failure instanceof Error error) {
			throw error;
		}
		if (failure != null) {
			throw new IllegalStateException("Failed to stop Tomcat", failure);
		}
	}

	@Override
	public int getPort() {
		return port;
	}

}
