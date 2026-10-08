package org.springframework.testfixture.beans;

import java.util.HashSet;
import java.util.Set;

import org.springframework.beans.factory.FactoryBean;

/**
 * @author hch
 * @date 2026/9/22
 */
public class ConvertersFactoryBean implements FactoryBean<Set<?>> {

	@Override
	public Set<?> getObject() throws Exception {
		HashSet<Object> converters = new HashSet<>();
		StringToLocalDateConverter dateConverter = new StringToLocalDateConverter("yyyy-MM-dd");
		converters.add(dateConverter);
		return converters;
	}

	@Override
	public boolean isSingleton() {
		return true;
	}

	@Override
	public Class<?> getObjectType() {
		return Set.class;
	}

}