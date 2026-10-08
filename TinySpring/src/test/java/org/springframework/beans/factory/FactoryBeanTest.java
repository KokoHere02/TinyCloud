package org.springframework.beans.factory;

import java.util.Map;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.testfixture.beans.Car;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;

public class FactoryBeanTest {

	@Test
	public void returnsOrdinaryBeanByNameAndType() {
		DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
		factory.registerBeanDefinition("ordinary", new BeanDefinition(Car.class));
		Car car = factory.getBean("ordinary", Car.class);
		Assert.assertSame(car, factory.getBean(Car.class));
		Assert.assertSame(car, factory.getBeansOfType(Car.class).get("ordinary"));
	}

	@Test
	public void factoryReferenceDoesNotCreateProduct() {
		DefaultListableBeanFactory factory = createFactory(CountingCarFactory.class);
		CountingCarFactory carFactory = factory.getBean("&car", CountingCarFactory.class);
		Assert.assertEquals(0, carFactory.calls);
		Assert.assertSame(carFactory, factory.getBean("&car"));
		Assert.assertNull(factory.getSingleton("&car", false));
		Assert.assertEquals(0, carFactory.calls);
	}

	@Test
	public void singletonProductIsSharedAcrossLookupMethods() {
		DefaultListableBeanFactory factory = createFactory(CountingCarFactory.class);
		Car car = factory.getBean("car", Car.class);
		Assert.assertSame(car, factory.getBean("car"));
		Assert.assertSame(car, factory.getBean(Car.class));
		Assert.assertSame(car, factory.getBeansOfType(Car.class).get("car"));
		CountingCarFactory carFactory = factory.getBean("&car", CountingCarFactory.class);
		Assert.assertEquals(1, carFactory.calls);
		Assert.assertSame(carFactory, factory.getBean("&car"));
	}

	@Test
	public void resolvesProductByTypeWithoutProductDefinition() {
		DefaultListableBeanFactory factory = createFactory(CountingCarFactory.class);
		Assert.assertNotNull(factory.getBean(Car.class));
		Assert.assertEquals(CountingCarFactory.class, factory.getBeanDefinition("car").getBeanClass());
	}

	@Test
	public void typeQueriesExcludeUnrelatedBeansAndDoNotCreateUnmatchedProducts() {
		DefaultListableBeanFactory factory = createFactory(CountingCarFactory.class);
		factory.registerBeanDefinition("ordinary", new BeanDefinition(OrdinaryBean.class));
		Map<String, OrdinaryBean> beans = factory.getBeansOfType(OrdinaryBean.class);
		Assert.assertEquals(1, beans.size());
		Assert.assertSame(factory.getBean("ordinary"), beans.get("ordinary"));
		CountingCarFactory carFactory = factory.getBean("&car", CountingCarFactory.class);
		Assert.assertEquals(0, carFactory.calls);
		Assert.assertTrue(factory.getBeansOfType(Runnable.class).isEmpty());
		Assert.assertThrows(BeansException.class, () -> factory.getBean(Runnable.class));
		Assert.assertEquals(0, carFactory.calls);
	}

	@Test
	public void multipleMatchingProductsAreRejectedWithoutCreatingProducts() {
		DefaultListableBeanFactory factory = createFactory(CountingCarFactory.class);
		factory.registerBeanDefinition("anotherCar", new BeanDefinition(CountingCarFactory.class));
		Assert.assertThrows(BeansException.class, () -> factory.getBean(Car.class));
		Assert.assertEquals(0, factory.getBean("&car", CountingCarFactory.class).calls);
		Assert.assertEquals(0, factory.getBean("&anotherCar", CountingCarFactory.class).calls);
		Map<String, Car> cars = factory.getBeansOfType(Car.class);
		Assert.assertEquals(2, cars.size());
		Assert.assertSame(factory.getBean("car"), cars.get("car"));
		Assert.assertSame(factory.getBean("anotherCar"), cars.get("anotherCar"));
	}

	@Test
	public void nonSingletonProductsAreCreatedForEveryLookup() {
		DefaultListableBeanFactory factory = createFactory(NonSingletonCarFactory.class);
		Car first = factory.getBean("car", Car.class);
		Car second = factory.getBean(Car.class);
		Assert.assertNotSame(first, second);
		CountingCarFactory carFactory = factory.getBean("&car", CountingCarFactory.class);
		Assert.assertEquals(2, carFactory.calls);
		Assert.assertSame(carFactory, factory.getBean("&car"));
	}

	@Test
	public void containsBeanDistinguishesFactoriesWithoutInitializingBeans() {
		DefaultListableBeanFactory factory = createFactory(CountingCarFactory.class);
		factory.registerBeanDefinition("ordinary", new BeanDefinition(OrdinaryBean.class));
		assertContainsSemantics(factory);
		Assert.assertNull(factory.getSingleton("car", false));
		Assert.assertNull(factory.getSingleton("ordinary", false));
		CountingCarFactory carFactory = factory.getBean("&car", CountingCarFactory.class);
		factory.getBean("ordinary");
		assertContainsSemantics(factory);
		Assert.assertEquals(0, carFactory.calls);
	}

	@Test
	public void ordinaryBeanCannotBeDereferencedAsFactoryBeforeOrAfterCaching() {
		DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
		factory.registerBeanDefinition("ordinary", new BeanDefinition(OrdinaryBean.class));
		Assert.assertThrows(BeansException.class, () -> factory.getBean("&ordinary"));
		Assert.assertNotNull(factory.getBean("ordinary"));
		Assert.assertThrows(BeansException.class, () -> factory.getBean("&ordinary"));
	}

	@Test
	public void invalidAndMissingNamesAreRejected() {
		DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
		for (String name : new String[]{null, "", "&", "missing", "&missing"}) {
			Assert.assertFalse(factory.containsBean(name));
			Assert.assertThrows(BeansException.class, () -> factory.getBean(name));
		}
	}

	private DefaultListableBeanFactory createFactory(Class<?> factoryType) {
		DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
		factory.registerBeanDefinition("car", new BeanDefinition(factoryType));
		return factory;
	}

	private void assertContainsSemantics(DefaultListableBeanFactory factory) {
		Assert.assertTrue(factory.containsBean("car"));
		Assert.assertTrue(factory.containsBean("&car"));
		Assert.assertTrue(factory.containsBean("ordinary"));
		Assert.assertFalse(factory.containsBean("&ordinary"));
	}

	public static class OrdinaryBean {
	}

	public static class CountingCarFactory implements FactoryBean<Car> {

		private int calls;

		@Override
		public Car getObject() {
			calls++;
			return new Car();
		}

		@Override
		public boolean isSingleton() {
			return true;
		}

		@Override
		public Class<?> getObjectType() {
			return Car.class;
		}
	}

	public static class NonSingletonCarFactory extends CountingCarFactory {

		@Override
		public boolean isSingleton() {
			return false;
		}
	}

	@Test
	public void testFactoryBean() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:beans/factory-bean.xml");

		Car car = applicationContext.getBean("car", Car.class);
		applicationContext.getBean("car");
		Assert.assertEquals("porsche", car.getBrand());
	}
}
