package org.springframework.beans.factory;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.beans.Person;

/**
 * @author hch
 * @date 2026/9/21
 */
public class AutowiredAnnotationTest {

	@Test
	public void testAutowiredAnnotation() {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:beans/autowired-annotation.xml");
		Person person = applicationContext.getBean(Person.class);
		Assert.assertNotNull(person.getCar());
	}

}