package org.springframework.web.servlet;

import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/10/2
 */
public abstract class FrameworkServlet extends HttpServletBean {

	private ConfigurableApplicationContext applicationContext;
	private boolean ownsApplicationContext;
	public static final String CONTEXT_CONFIG_LOCATION =
		"contextConfigLocation";

	public static final String CONTEXT_CONFIG_CLASSES =
		"contextConfigClasses";

	protected FrameworkServlet() {
	}

	protected FrameworkServlet(ConfigurableApplicationContext applicationContext) {
		this.applicationContext = Objects.requireNonNull(applicationContext);
	}

	@Override
	protected void initServletBean() throws ServletException {
		if (applicationContext != null && !ownsApplicationContext) {
			onRefresh(applicationContext);
			return;
		}
		String location = getInitParameter(CONTEXT_CONFIG_LOCATION);
		String classes = getInitParameter(CONTEXT_CONFIG_CLASSES);

		boolean hasLocation = location != null && !location.isBlank();
		boolean hasClasses = classes != null && !classes.isBlank();

		if (hasLocation == hasClasses) {
			throw new ServletException(
				"Configure exactly one of contextConfigLocation or contextConfigClasses");
		}
		String parameterName = hasLocation ? CONTEXT_CONFIG_LOCATION : CONTEXT_CONFIG_CLASSES;
		String[] values = Arrays.stream((hasLocation ? location : classes).split(","))
			.map(String::trim)
			.filter(value -> !value.isEmpty())
			.toArray(String[]::new);
		if (values.length == 0) {
			throw new ServletException("Missing " + parameterName);
		}
		try {
			ownsApplicationContext = true;
			if (hasLocation) {
				applicationContext = new ClassPathXmlApplicationContext(values);
			} else {
				Class<?>[] configurationClasses = new Class<?>[values.length];
				ClassLoader classLoader =
					Thread.currentThread().getContextClassLoader();
				for (int i = 0; i < values.length; i++) {
					configurationClasses[i] =
						Class.forName(values[i], false, classLoader);
				}
				applicationContext = new AnnotationConfigApplicationContext(configurationClasses);
			}
			onRefresh(applicationContext);
		} catch (Exception e) {
			if (ownsApplicationContext && applicationContext != null) {
				try {
					applicationContext.close();
				} catch (Exception closeException) {
					e.addSuppressed(closeException);
				}
			}
			throw new ServletException("Failed to initialize MVC context" , e);
		}
	}
	protected void onRefresh(ApplicationContext context)
		throws ServletException {
	}

	@Override
	protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
		processRequest(req, resp);
	}

	@Override
	protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
		processRequest(req, resp);
	}

	@Override
	protected void doPatch(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
		processRequest(req, resp);
	}

	@Override
	protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
		processRequest(req, resp);
	}

	@Override
	protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
		processRequest(req, resp);
	}

	@Override
	protected void doOptions(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
		processRequest(req, resp);
	}

	protected final void processRequest(
		HttpServletRequest req,
		HttpServletResponse resp
	) throws ServletException, IOException {
		try {
			doService(req, resp);
		} catch (ServletException | IOException e) {
			throw e;
		} catch (Exception e) {
			throw new ServletException("Request processing failed", e);
		}
	}
	protected abstract void doService(
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception;

	@Override
	public void destroy() {
		try {
			if (ownsApplicationContext && applicationContext != null) {
				applicationContext.close();
			}
		} finally {
			super.destroy();
		}
	}
}
