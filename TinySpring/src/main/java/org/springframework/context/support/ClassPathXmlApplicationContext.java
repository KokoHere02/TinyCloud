package org.springframework.context.support;

/**
 * @author hch
 * @date 2026/9/13
 */
public class ClassPathXmlApplicationContext extends AbstractXmlApplicationContext {

	private String[] configLocations;

	public ClassPathXmlApplicationContext(String configLocation) {
		this(new String[]{configLocation});
	}

	public ClassPathXmlApplicationContext(String[] configLocations) {
		this.configLocations = configLocations;
		refresh();
	}

	public String[] getConfigLocations() {
		return configLocations;
	}

}