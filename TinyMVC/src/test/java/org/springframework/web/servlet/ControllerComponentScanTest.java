package org.springframework.web.servlet;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.mvc.controllerscan.ControllerScanFixture.*;
import org.springframework.web.annotations.RequestMapping;

import static org.junit.Assert.*;

/** Tests real XML scanning and bean creation across TinyMVC and TinySpring. */
public class ControllerComponentScanTest {
    private ClassPathXmlApplicationContext context;

    @Before
    public void openContext() throws Exception {
        context = new ClassPathXmlApplicationContext("classpath:mvc/controller-scan.xml");
    }

    @After
    public void closeContext() {
        if (context != null) context.close();
    }

    @Test
    public void controllerIsRegisteredByDefaultNameAndType() {
        UserController controller = context.getBean("userController", UserController.class);
        assertNotNull(controller);
        assertSame(controller, context.getBean(UserController.class));
        assertEquals(Set.of("userController"), context.getBeansOfType(UserController.class).keySet());
    }

    @Test
    public void explicitControllerNameIsPreserved() {
        assertSame(context.getBean(NamedController.class), context.getBean("users"));
        assertFalse(context.containsBean("namedController"));
    }

    @Test
    public void blankControllerNameFallsBackToClassName() {
        assertSame(context.getBean(BlankNameController.class), context.getBean("blankNameController"));
        assertFalse(context.containsBean("   "));
        assertFalse(context.containsBean(""));
    }

    @Test
    public void componentDefaultAndExplicitNamesStillWork() {
        assertSame(context.getBean(GreetingService.class), context.getBean("greetingService"));
        assertSame(context.getBean(NamedService.class), context.getBean("customService"));
        assertFalse(context.containsBean("namedService"));
    }

    @Test
    public void controllerReceivesAutowiredDependencyFromSameContext() {
        UserController controller = context.getBean(UserController.class);
        assertSame(context.getBean(GreetingService.class), controller.getGreetingService());
        assertEquals("hello from injected service", controller.detail());
    }

    @Test
    public void controllerWithSetterReceivesAutowiredDependency() {
        SetterController controller = context.getBean(SetterController.class);
        assertSame(context.getBean(GreetingService.class), controller.getGreetingService());
    }

    @Test
    public void scanExcludesPlainClassesInterfacesAbstractClassesAndAnnotations() {
        assertTrue(context.getBeansOfType(PlainClass.class).isEmpty());
        assertTrue(context.getBeansOfType(ControllerInterface.class).isEmpty());
        assertTrue(context.getBeansOfType(AbstractController.class).isEmpty());
        assertFalse(context.containsBean("componentMarker"));
        assertEquals(Set.of("userController", "users", "setterController", "blankNameController", "greetingService",
                "customService", ClassPathBeanDefinitionScanner.AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME),
            new HashSet<>(Arrays.asList(context.getBeanDefinitionsName())));
    }

    @Test
    public void requestMappingAloneDoesNotRegisterBean() {
        assertFalse(context.containsBean("mappingOnlyController"));
        assertTrue(context.getBeansOfType(MappingOnlyController.class).isEmpty());
    }

    @Test
    public void requestMappingIsReadableOnClassAndMethodAtRuntime() throws Exception {
        assertNotNull(context.getBean(UserController.class));
        RequestMapping classMapping = UserController.class.getAnnotation(RequestMapping.class);
        RequestMapping methodMapping = UserController.class.getMethod("detail").getAnnotation(RequestMapping.class);
        assertNotNull(classMapping);
        assertNotNull(methodMapping);
        assertEquals("/users", classMapping.value());
        assertEquals("/detail", methodMapping.value());
    }
}
