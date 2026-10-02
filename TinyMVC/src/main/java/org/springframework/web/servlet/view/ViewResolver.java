package org.springframework.web.servlet.view;


/**
 * @author hch
 * @date 2026/10/2
 */
public interface ViewResolver {

	View resolveViewName(String viewName) throws Exception;
}
