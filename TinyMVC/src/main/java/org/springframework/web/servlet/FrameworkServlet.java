package org.springframework.web.servlet;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/10/2
 */
public abstract class FrameworkServlet extends HttpServletBean {

	private ConfigurableApplicationContext applicationContext;

	@Override
	protected void initServletBean() throws ServletException {
		String location = getInitParameter("contextConfigLocation");
		if (location == null || location.isBlank()) {
			throw new ServletException("Missing contextConfigLocation");
		}
		try {
			applicationContext = new ClassPathXmlApplicationContext(location.trim());
			onRefresh(applicationContext);
		} catch (Exception e) {
			if (applicationContext != null) {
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
			if (applicationContext != null) {
				applicationContext.close();
			}
		} finally {
			super.destroy();
		}
	}
}
