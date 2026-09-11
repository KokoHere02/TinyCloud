package org.springframework.beans;

import java.util.ArrayList;
import java.util.List;

/**
 * @author hch
 * @date 2026/9/10
 */
public class PropertyValues {

	private final List<PropertyValue> propertyValueList = new ArrayList<>();

	public void addPropertyValue(PropertyValue py) {
		int n = this.propertyValueList.size();
		for (int i = 0; i < n; i++) {
			PropertyValue propertyValue = propertyValueList.get(i);
			if (py.getName().equals(propertyValue.getName())) {
				propertyValueList.set(i, py);
				return;
			}
		}
		propertyValueList.add(py);
	}

	public List<PropertyValue> getPropertyValueList() {
		return propertyValueList;
	}

}