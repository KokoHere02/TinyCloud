package org.springframework.beans;

import org.springframework.TargetObj;
import org.junit.Assert;
import org.junit.Test;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;

/**
 * @author hch
 * @date 2026/9/9
 */
public class BeanFactoryTest {

	@Test
	public void shouldCreateBeanFromRegisteredDefinition() throws Exception {
		DefaultListableBeanFactory beanRegistry = new DefaultListableBeanFactory();

		TargetObj obj = new TargetObj("testService");
		beanRegistry.registerBeanDefinition("testService", new BeanDefinition(obj.getClass()));

		TargetObj testService = (TargetObj) beanRegistry.getBean("testService");

		Assert.assertNotNull(testService);
		Assert.assertEquals("testService", testService.getName());

	}

	@Test
	public void shouldReturnSameInstanceForRepeatedLookup() throws Exception {
		DefaultListableBeanFactory beanRegistry = new DefaultListableBeanFactory();
		beanRegistry.registerBeanDefinition("testService", new BeanDefinition(TargetObj.class));

		Object firstLookup = beanRegistry.getBean("testService");
		Object secondLookup = beanRegistry.getBean("testService");

		Assert.assertSame(firstLookup, secondLookup);
	}

	@Test(expected = BeansException.class)
	public void shouldThrowExceptionWhenBeanIsNotRegistered() throws Exception {
		new DefaultListableBeanFactory().getBean("missingBean");
	}
}
