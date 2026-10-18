package org.springframework.example;

import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.catalina.Context;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;

import org.springframework.batis.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.DispatcherServlet;

@Configuration
@MapperScan(basePackages = {"org.springframework.example.mapper"})
public class Application {
	public static void main(String[] args) throws Exception {
		String config = "classpath:annotation-infrastructure.xml,classpath:applicationContext.xml,classpath:transaction-context.xml,classpath:transaction-datasource.xml";
		new Application().tomcatSetUp(8080, config);
	}

	private void tomcatSetUp(int port, String config) throws Exception {
		Path baseDir = Files.createDirectories(
			Path.of("target", "tomcat")
		).toAbsolutePath();
		Path docBase = Files.createDirectories(
			baseDir.resolve("webroot")
		);
		Tomcat tomcat = new Tomcat();
		tomcat.setBaseDir(baseDir.toString());
		tomcat.setPort(port);

		// 嵌入式模式下显式创建 HTTP Connector
		tomcat.getConnector();
		// 空字符串表示根应用，无 /app 前缀
		Context context = tomcat.addContext("", docBase.toString());

		// 让 Web 应用可以访问当前测试类路径中的类和资源
		context.setParentClassLoader(
			this.getClass().getClassLoader()
		);
		DispatcherServlet servlet = new DispatcherServlet();

		Wrapper wrapper = Tomcat.addServlet(
			context, "dispatcher", servlet
		);
		wrapper.addInitParameter(
			"contextConfigLocation",
			config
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
