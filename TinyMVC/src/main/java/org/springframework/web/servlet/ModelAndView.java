package org.springframework.web.servlet;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author hch
 * @date 2026/10/2
 */
public class ModelAndView {

	private String viewName;
	private final Map<String, Object> model = new LinkedHashMap<>();

	public ModelAndView(String viewName) {
		this.viewName = viewName;
	}

	public ModelAndView() {
	}

	public ModelAndView addObject(String name, Object value) {
		model.put(name, value);
		return this;
	}

	public String getViewName() {
		return viewName;
	}

	public void setViewName(String viewName) {
		this.viewName = viewName;
	}

	public Map<String, Object> getModel() {
		return model;
	}

}