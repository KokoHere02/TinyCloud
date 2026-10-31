package org.springframework.boot.web.server.tomcat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import jakarta.servlet.Servlet;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.core.StandardContext;

import org.springframework.boot.web.server.ServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/10/20
 */
public class TomcatServletWebServerFactory implements ServletWebServerFactory {

	private final Environment environment;

	public TomcatServletWebServerFactory(Environment environment) {
		this.environment = environment;
	}

	@Override
	public WebServer getWebServer(Servlet dispatcherServlet) {
		Tomcat tomcat = new Tomcat();

		int port = environment.getProperty(
			"server.port", Integer.class, 8080);
		tomcat.setPort(port);
		tomcat.getConnector();
		Path baseDir;
		try {
			baseDir = Files.createTempDirectory("mini-tomcat-");
		} catch (IOException e) {
			throw new IllegalStateException(
				"Failed to create Tomcat directory", e);
		}
		tomcat.setBaseDir(baseDir.toString());

		StandardContext context = (StandardContext) tomcat.addContext(
			"", baseDir.toString());
		ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
		context.setParentClassLoader(classLoader != null ? classLoader : dispatcherServlet.getClass().getClassLoader());
		context.setFailCtxIfServletStartFails(true);

		Wrapper wrapper = Tomcat.addServlet(
			context, "dispatcherServlet", dispatcherServlet);

		wrapper.setLoadOnStartup(1);
		wrapper.addMapping("/");

		return new TomcatWebServer(tomcat);
	}

}
