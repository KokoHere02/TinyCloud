package org.springframework;

/**
 * @author hch
 * @date 2026/9/9
 */
public class TargetObj {

	private String name;

	public TargetObj(String name) {
		this.name = name;
	}

	public TargetObj() {
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

}