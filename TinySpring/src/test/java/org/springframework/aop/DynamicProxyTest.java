package org.springframework.aop;

import org.springframework.testfixture.aop.WorldService;
import org.springframework.testfixture.aop.WorldServiceImpl;
import org.springframework.testfixture.aop.WorldServiceInterceptor;
import org.springframework.testfixture.aop.WorldServiceBeforeAdvice;
import org.springframework.testfixture.aop.WorldServiceAfterAdvice;
import org.springframework.testfixture.aop.WorldServiceAfterReturnAdvice;
import org.springframework.testfixture.aop.WorldServiceAroundAdvice;

import org.aopalliance.intercept.MethodInterceptor;
import java.util.Collections;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Proxy;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;

import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.aop.framework.CglibAopProxy;
import org.springframework.aop.framework.JdkDynamicAopProxy;
import org.springframework.aop.framework.ProxyFactory;

/**
 * @author hch
 * @date 2026/9/19
 */
public class DynamicProxyTest {

	private AdvisedSupport advisedSupport;

    @Test
    public void testJdkDynamicProxy() {
        WorldService proxy = (WorldService) new JdkDynamicAopProxy(advisedSupport).getProxy();
        assertTrue(Proxy.isProxyClass(proxy.getClass()));
        assertOutput(proxy, "Do something before the earth explodes",
                "The Earth is going to explode", "Do something after the earth explodes");
    }
	@Before
	public void setup() {
		advisedSupport = new AdvisedSupport();
		WorldService worldService = new WorldServiceImpl();

		TargetSource targetSource = new TargetSource(worldService);
		WorldServiceInterceptor serviceInterceptor = new WorldServiceInterceptor();

		advisedSupport.setTargetSource(targetSource);
		setSingleAdvisor(serviceInterceptor);

	}

	@Test
	public void testCglibDynamicProxy() {
		WorldService proxy = (WorldService) new CglibAopProxy(advisedSupport).getProxy();
		assertOutput(proxy, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");
	}

	@Test
	public void testProxyFactory() {
		advisedSupport.setProxyTargetClass(false);
		ProxyFactory proxyFactory = configuredFactory();
		WorldService proxy = (WorldService) proxyFactory.getProxy();
		assertOutput(proxy, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");

		advisedSupport.setProxyTargetClass(true);
		ProxyFactory factory = configuredFactory();
		WorldService proxy2 = (WorldService)factory.getProxy();
		assertTrue(Proxy.isProxyClass(proxy.getClass()));
		assertTrue(proxy2 instanceof WorldServiceImpl);
		assertNotEquals(WorldServiceImpl.class, proxy2.getClass());
		assertOutput(proxy2, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");
	}

	@Test
	public void testBeforeAdvice() {
		WorldServiceBeforeAdvice beforeAdvice = new WorldServiceBeforeAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setBeforeAdvice(beforeAdvice);
		setSingleAdvisor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "WorldServiceBeforeAdvice invock method before.....", "The Earth is going to explode");
	}

	@Test
	public void testAfterAdvice() {
		WorldServiceAfterAdvice beforeAdvice = new WorldServiceAfterAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAfterAdvice(beforeAdvice);
		setSingleAdvisor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "The Earth is going to explode", "WorldServiceAdvice invock method after.....");
	}

	@Test
	public void testAfterReturnAdvice() {
		WorldServiceAfterReturnAdvice afterReturnAdvice = new WorldServiceAfterReturnAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAfterReturningAdvice(afterReturnAdvice);
		setSingleAdvisor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "The Earth is going to explode", "WorldServiceAdvice invock method afterReturn value.....  null");
	}

	@Test
	public void testAroundAdvice() {
		WorldServiceAroundAdvice aroundAdvice = new WorldServiceAroundAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAroundAdvice(aroundAdvice);
		setSingleAdvisor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "[before]WorldServiceAdvice invock method AroundAdvice.....  ", "The Earth is going to explode", "[after]WorldServiceAdvice invock method AroundAdvice.....  ");
	}

    @Test
    public void testAdvisor() {
        GenericInterceptor interceptor = new GenericInterceptor();
        interceptor.setBeforeAdvice(new WorldServiceBeforeAdvice());
        setSingleAdvisor(interceptor);
        assertTrue(advisedSupport.getAdvisors().get(0) instanceof PointcutAdvisor);
        WorldService proxy = (WorldService) configuredFactory().getProxy();
        assertOutput(proxy, "WorldServiceBeforeAdvice invock method before.....",
                "The Earth is going to explode");
    }

    private void setSingleAdvisor(MethodInterceptor interceptor) {
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        advisor.setExpression("execution(* org.springframework.testfixture.aop.WorldService.explode(..))");
        advisor.setAdvice(interceptor);
        advisedSupport.setAdvisors(Collections.singletonList(advisor));
    }
    private ProxyFactory configuredFactory() {
        ProxyFactory factory = new ProxyFactory();
        factory.setTargetSource(advisedSupport.getTargetSource());
        factory.setAdvisors(advisedSupport.getAdvisors());

        factory.setProxyTargetClass(advisedSupport.isProxyTargetClass());
        return factory;
    }

    private void assertOutput(WorldService service, String... lines) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream captured = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(captured);
            service.explode();
        } finally {
            System.setOut(original);
        }
        assertEquals(String.join(System.lineSeparator(), lines) + System.lineSeparator(),
                output.toString(StandardCharsets.UTF_8));
    }
}
