package org.springframework.core.env;

import java.util.ArrayList;
import java.util.List;

/**
 * @author hch
 * @date 2026/10/20
 */
public class MutablePropertySources {

	private final List<PropertySource<?>> sources = new ArrayList<>();

	public MutablePropertySources() {
	}

	public void addFirst(PropertySource<?> source){
		sources.addFirst(source);
	}

	public void addLast(PropertySource<?> source) {
		sources.add(source);
	}

	public void addBefore(String name, PropertySource<?> source) {
		int index = findIndexByName(name);
		if (index != Integer.MAX_VALUE) {
			sources.add(index, source);
			return;
		}
		throw new IllegalArgumentException("Unable to find configuration property with name = " + name);
	}

	private int findIndexByName(String name) {
		int index = Integer.MAX_VALUE;
		for (int i = 0; i < sources.size(); i++) {
			if (sources.get(i).getName().equals(name)) {
				index = i;
				break;
			}
		}
		return index;
	}

	public void addAfter(String name, PropertySource<?> source) {
		int index = findIndexByName(name);
		if (index != Integer.MAX_VALUE) {
			sources.add(index + 1, source);
			return;
		}
	}

	public List<PropertySource<?>> getSources() {
		return sources;
	}

}
