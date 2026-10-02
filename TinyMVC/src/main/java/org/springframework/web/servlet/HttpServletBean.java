package org.springframework.web.servlet;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;

/**
 * @author hch
 * @date 2026/10/2
 */
public abstract class HttpServletBean extends HttpServlet {

	@Override
	public final void init() throws ServletException {
		initServletBean();
	}

	protected void initServletBean() throws ServletException {

	}

}
