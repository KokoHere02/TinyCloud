package org.springframework.web.servlet;

import java.lang.reflect.Proxy;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.testfixture.mvc.advicescan.AdviceScanFixture.*;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** Uses XML component scanning and the public Servlet lifecycle, with no manual resolver setup. */
public class ControllerAdviceScanIntegrationTest {
    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        @Override protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context = context; super.onRefresh(context);
        }
    }
    private InspectableServlet servlet;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Before public void start() throws Exception {
        servlet = new InspectableServlet();
        ServletConfig config = (ServletConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ServletConfig.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0])
                    ? "classpath:mvc/controller-advice-scan.xml" : null;
                case "getServletName" -> "advice-scan-test";
                case "getServletContext" -> null;
                default -> throw new AssertionError(method.getName());
            });
        servlet.init(config);
    }
    @After public void stop() { if (servlet != null) servlet.destroy(); }

    @Test public void scannedNamedAdviceReceivesAutowiredServiceAndHandlesControllerFailure() throws Exception {
        NamedAdvice advice = servlet.context.getBean("globalErrors", NamedAdvice.class);
        ScannedController controller = servlet.context.getBean(ScannedController.class);
        assertSame(advice, servlet.context.getBean(NamedAdvice.class));
        assertSame(servlet.context.getBean(ErrorMessages.class), advice.getMessages());
        assertFalse(servlet.context.containsBean("namedAdvice"));
        assertTrue(servlet.context.containsBean("defaultAdvice"));
        assertTrue(servlet.context.containsBean("blankAdvice"));

        MockMvcExchange exchange = new MockMvcExchange("/scanned/error");
        servlet.service(exchange.request, exchange.response);

        assertEquals(422, exchange.status);
        assertEquals("application/json", exchange.contentType);
        assertEquals(JSON.readTree("{\"message\":\"请求失败：参数无效\",\"path\":\"/app/scanned/error\"}"),
            JSON.readTree(exchange.body()));
        assertEquals(1, controller.calls);
        assertEquals(1, advice.calls);
        assertSame(controller.invalid, advice.seen);
        assertEquals(0, exchange.forwards);
    }

    @Test public void scannedAdviceCanRenderErrorViewWhenEarlierAdviceDoesNotMatch() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/scanned/view-error");
        servlet.service(exchange.request, exchange.response);

        assertEquals(503, exchange.status);
        assertEquals("/WEB-INF/views/errors/unavailable.jsp", exchange.forwardedPath);
        assertEquals("暂时不可用", exchange.forwardedAttributes.get("message"));
        assertEquals(1, exchange.forwards);
        assertEquals("", exchange.body());
        assertEquals(1, servlet.context.getBean(ScannedController.class).calls);
        assertEquals(1, servlet.context.getBean(DefaultAdvice.class).calls);
        assertEquals(0, servlet.context.getBean(NamedAdvice.class).calls);
    }
}
