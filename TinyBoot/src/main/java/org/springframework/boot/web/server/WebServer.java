package org.springframework.boot.web.server;

/**
 * @author hch
 * @date 2026/10/20
 */
public interface WebServer {
	void start();
	void stop();
	int getPort();
}