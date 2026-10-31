package org.springframework.boot.web.server;

import jakarta.servlet.Servlet;

/**
 * @author hch
 * @date 2026/10/20
 */
public interface ServletWebServerFactory {

	WebServer getWebServer(Servlet dispatcherServlet);

}
