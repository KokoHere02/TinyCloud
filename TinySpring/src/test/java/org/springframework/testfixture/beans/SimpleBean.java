package org.springframework.testfixture.beans;

/**
 * @author hch
 * @date 2026/9/9
 */
public class SimpleBean {

	private String name;

	public SimpleBean(String name) {
		this.name = name;
	}

	public SimpleBean() {
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

}