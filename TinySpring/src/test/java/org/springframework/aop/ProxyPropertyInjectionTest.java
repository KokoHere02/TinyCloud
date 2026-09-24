package org.springframework.aop;

import org.springframework.testfixture.aop.WorldService;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/9/22
 */
public class ProxyPropertyInjectionTest {

	@Test
	public void testPopulateProxyBeanWithPropertyValues() {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:aop/populate-proxy-bean-with-property-values.xml");

		try {
			WorldService worldService = applicationContext.getBean("worldService", WorldService.class);
			Assert.assertTrue(java.lang.reflect.Proxy.isProxyClass(worldService.getClass()));
			Assert.assertEquals("earth", worldService.getName());
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            PrintStream original = System.out;
            try (PrintStream captured = new PrintStream(output, true, StandardCharsets.UTF_8)) {
                System.setOut(captured);
                worldService.explode();
            } finally {
                System.setOut(original);
            }
            Assert.assertEquals("WorldServiceBeforeAdvice invock method before....."
                    + System.lineSeparator() + "The Earth is going to explode"
                    + System.lineSeparator(), output.toString(StandardCharsets.UTF_8));
		} finally {
			applicationContext.close();
		}
	}
}
