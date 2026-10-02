package org.springframework.web.servlet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;

/**
 * @author hch
 * @date 2026/10/2
 */
public class TomcatStartup {

	public static void main(String[] args) throws LifecycleException, IOException {
		Path baseDir = Files.createDirectories(
			Path.of("target", "tomcat")
		).toAbsolutePath();
		Path docBase = Files.createDirectories(
			baseDir.resolve("webroot")
		);
		Tomcat tomcat = new Tomcat();
		tomcat.setBaseDir(baseDir.toString());
		tomcat.setPort(8080);

		// 嵌入式模式下显式创建 HTTP Connector
		tomcat.getConnector();
		// 空字符串表示根应用，无 /app 前缀
		Context context = tomcat.addContext("", docBase.toString());

		// 让 Web 应用可以访问当前测试类路径中的类和资源
		context.setParentClassLoader(
			TomcatStartup.class.getClassLoader()
		);
		DispatcherServlet servlet = new DispatcherServlet();

		Wrapper wrapper = Tomcat.addServlet(
			context, "dispatcher", servlet
		);
		wrapper.addInitParameter(
			"contextConfigLocation",
			"classpath:mvc/dispatcher.xml"
		);
		wrapper.setLoadOnStartup(1);

		context.addServletMappingDecoded("/", "dispatcher");

		try {
			tomcat.start();

			tomcat.getServer().await();
		} finally {
			try {
				tomcat.stop();
			} finally {
				tomcat.destroy();
			}
		}
	}

}
