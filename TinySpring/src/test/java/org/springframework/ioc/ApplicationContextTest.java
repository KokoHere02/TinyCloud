package org.springframework.ioc;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.beans.Car;
import org.springframework.beans.Person;
import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/9/13
 */
public class ApplicationContextTest {

	@Test
	public void testApplicationContext()  {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:spring.xml");

		Person person = (Person) applicationContext.getBean("person");
		System.out.println(person);
		//name属性在CustomBeanFactoryPostProcessor中被修改为ivy
		Assert.assertEquals("ivy", person.getName());

		Car car = (Car) applicationContext.getBean("car");
		System.out.println(car);
		//brand属性在CustomerBeanPostProcessor中被修改为lamborghini
		Assert.assertEquals("car", car.getName());
	}

}