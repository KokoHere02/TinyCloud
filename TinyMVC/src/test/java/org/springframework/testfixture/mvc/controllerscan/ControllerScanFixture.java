package org.springframework.testfixture.mvc.controllerscan;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.RequestMapping;

/** Isolated scan package containing both eligible and excluded types. */
public class ControllerScanFixture {
    @Controller
    @RequestMapping("/users")
    public static class UserController {
        @Autowired
        private GreetingService greetingService;

        @RequestMapping("/detail")
        public String detail() { return greetingService.greet(); }

        public GreetingService getGreetingService() { return greetingService; }
    }

    @Controller("users")
    public static class NamedController { }

    @Controller
    public static class SetterController {
        @Autowired
        private GreetingService greetingService;

        public void setGreetingService(GreetingService greetingService) {
            this.greetingService = greetingService;
        }

        public GreetingService getGreetingService() { return greetingService; }
    }

    @Controller("   ")
    public static class BlankNameController { }

    @Component
    public static class GreetingService {
        public String greet() { return "hello from injected service"; }
    }

    @Component("customService")
    public static class NamedService { }

    public static class PlainClass { }

    @Controller
    public interface ControllerInterface { }

    @Controller
    public abstract static class AbstractController { }

    @Component
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface ComponentMarker { }

    @RequestMapping("/mapping-only")
    public static class MappingOnlyController { }
}
