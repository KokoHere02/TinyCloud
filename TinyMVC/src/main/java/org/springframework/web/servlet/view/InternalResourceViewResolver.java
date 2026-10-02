package org.springframework.web.servlet.view;

/**
 * @author hch
 * @date 2026/10/2
 */
public class InternalResourceViewResolver implements ViewResolver {

	private String prefix = "";
	private String suffix = "";

	public InternalResourceViewResolver() {
	}

	public InternalResourceViewResolver(String prefix, String suffix) {
		this.prefix = prefix;
		this.suffix = suffix;
	}

	public void setPrefix(String prefix) {
		this.prefix = prefix;
	}

	public void setSuffix(String suffix) {
		this.suffix = suffix;
	}

	@Override
	public View resolveViewName(String viewName) throws Exception {
		return new InternalResourceView(prefix + viewName + suffix);
	}

}
