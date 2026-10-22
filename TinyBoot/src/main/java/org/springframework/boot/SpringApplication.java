package org.springframework.boot;

import org.springframework.boot.system.EnvironmentLoader;
import org.springframework.boot.web.server.ServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.server.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * @author hch
 * @date 2026/10/20
 */
public class SpringApplication {

	public static ConfigurableApplicationContext run(
		Class<?> primarySource, String... args) {
		AnnotationConfigApplicationContext context = null;
		try {
			ConversionService conversionService = new DefaultConversionService();
			StandardEnvironment environment = EnvironmentLoader.load(args, null, conversionService);
			String webType = environment.getProperty("spring.main.web-application-type", "servlet");
			if (!"servlet".equalsIgnoreCase(webType) && !"none".equalsIgnoreCase(webType)) {
				throw new IllegalArgumentException("Unsupported web application type: " + webType);
			}
			context = "none".equalsIgnoreCase(webType)
				? new AnnotationConfigApplicationContext() : new ServletWebServerApplicationContext();
			context.setEnvironment(environment);
			context.register(primarySource);
			context.refresh();
			if (context instanceof ServletWebServerApplicationContext webContext) {
				DispatcherServlet servlet =
					context.getBean(DispatcherServlet.class);

				ServletWebServerFactory factory =
					context.getBean(ServletWebServerFactory.class);
				WebServer webServer = factory.getWebServer(servlet);
				webContext.setWebServer(webServer);
				webServer.start();
			}
			context.registerShutdownHook();
			return context;
		} catch (RuntimeException | Error failure) {
			try {
				if (context != null) {
					context.close();
				}
			} catch (RuntimeException | Error cleanupFailure) {
				if (failure != cleanupFailure) {
					failure.addSuppressed(cleanupFailure);
				}
			}
			throw failure;
		}
	}
}
