package org.springframework.boot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.boot.autoconfigure.context.event.ApplicationFailedEvent;
import org.springframework.boot.autoconfigure.context.event.ApplicationReadyEvent;
import org.springframework.boot.autoconfigure.context.event.ApplicationStartedEvent;
import org.springframework.boot.system.EnvironmentLoader;
import org.springframework.boot.web.server.ServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.server.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.event.SimpleApplicationEventMulticaster;
import org.springframework.core.Ordered;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * @author hch
 * @date 2026/10/20
 */
public class SpringApplication {

	private final Class<?> primarySource;

	private final List<ApplicationListener<?>> listeners =
		new ArrayList<>();

	public SpringApplication(Class<?> primarySource) {
		this.primarySource = Objects.requireNonNull(primarySource);
	}

	public void addListeners(ApplicationListener<?>... listeners) {
		for (ApplicationListener<?> listener : listeners) {
			this.listeners.add(Objects.requireNonNull(listener));
		}
	}

	public ConfigurableApplicationContext run(String... args) {
		String[] sourceArgs = args == null
			? new String[0]
			: args.clone();

		AnnotationConfigApplicationContext context = null;

		SimpleApplicationEventMulticaster events =
			new SimpleApplicationEventMulticaster();
		for (ApplicationListener<?> listener : listeners) {
			events.addApplicationListener(listener);
		}
		try {
			ApplicationArguments arguments =
				new DefaultApplicationArguments(sourceArgs);

			StandardEnvironment environment = EnvironmentLoader.load(
				sourceArgs,
				null,
				new DefaultConversionService()
			);
			String webType = environment.getProperty(
				"spring.main.web-application-type", "servlet"
			);
			if (!"servlet".equalsIgnoreCase(webType)
				&& !"none".equalsIgnoreCase(webType)) {

				throw new IllegalArgumentException(
					"Unsupported web application type: " + webType
				);
			}
			context = "none".equalsIgnoreCase(webType)
				? new AnnotationConfigApplicationContext()
				: new ServletWebServerApplicationContext();
			context.setEnvironment(environment);
			context.register(primarySource);
			context.refresh();
			for (ApplicationListener<?> listener :
				context.getBeansOfType(ApplicationListener.class).values()) {

				events.addApplicationListener(listener);
			}
			startWebServer(context);
			context.registerShutdownHook();
			events.multicastEvent(
				new ApplicationStartedEvent(this, sourceArgs, context)
			);
			callRunners(context, arguments);
			events.multicastEvent(
				new ApplicationReadyEvent(this, sourceArgs, context)
			);
			return context;
		} catch (Throwable failure) {
			if (failure instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			handleFailure(context, sourceArgs, events, failure);
			if (failure instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (failure instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(
				"Application startup failed", failure
			);
		}
	}

	private void startWebServer(AnnotationConfigApplicationContext context) {
		if (!(context instanceof ServletWebServerApplicationContext webContext)) {
			return;
		}

		DispatcherServlet servlet =
			context.getBean(DispatcherServlet.class);

		ServletWebServerFactory factory =
			context.getBean(ServletWebServerFactory.class);

		WebServer webServer = factory.getWebServer(servlet);

		// 先交给 context 持有，确保启动失败也能清理。
		webContext.setWebServer(webServer);
		webServer.start();
	}

	private void callRunners(
		ConfigurableApplicationContext context,
		ApplicationArguments arguments
	) throws Exception {
		Map<String, ApplicationRunner> applicationRunners =
			context.getBeansOfType(ApplicationRunner.class);
		Map<String, CommandLineRunner> commandLineRunners =
			context.getBeansOfType(CommandLineRunner.class);
		List<Object> runners = new ArrayList<>();
		Set<Object> seen = Collections.newSetFromMap(
			new IdentityHashMap<>()
		);
		for (String name : context.getBeanDefinitionsName()) {
			Object runner = applicationRunners.get(name);

			if (runner == null) {
				runner = commandLineRunners.get(name);
			}

			if (runner != null && seen.add(runner)) {
				runners.add(runner);
			}
		}
		runners.sort(Comparator.comparingInt(this::getOrder));
		for (Object runner : runners) {
			if (runner instanceof ApplicationRunner applicationRunner) {
				applicationRunner.run(arguments);
			}

			if (runner instanceof CommandLineRunner commandLineRunner) {
				commandLineRunner.run(arguments.getSourceArgs());
			}
		}
	}

	private int getOrder(Object runner) {
		return runner instanceof Ordered ordered
			? ordered.getOrder()
			: Integer.MAX_VALUE;
	}

	private void handleFailure(
		ConfigurableApplicationContext context,
		String[] args,
		SimpleApplicationEventMulticaster events,
		Throwable failure) {
		try {
			events.multicastEvent(
				new ApplicationFailedEvent(this, args, context, failure)
			);
		} catch (Throwable notificationFailure) {
			if (notificationFailure != failure) {
				failure.addSuppressed(notificationFailure);
			}
		}

		try {
			if (context != null) {
				context.close();
			}
		} catch (Throwable cleanupFailure) {
			if (cleanupFailure != failure) {
				failure.addSuppressed(cleanupFailure);
			}
		}
	}

	public static ConfigurableApplicationContext run(
		Class<?> primarySource, String... args) {
		return new SpringApplication(primarySource).run(args);
	}

}
