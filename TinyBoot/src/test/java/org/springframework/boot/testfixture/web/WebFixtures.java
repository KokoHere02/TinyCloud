package org.springframework.boot.testfixture.web;

import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;
import org.springframework.web.annotations.ExceptionHandler;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.RequestParam;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.annotations.ResponseStatus;
import org.springframework.web.enums.RequestMethod;

public class WebFixtures {
    @Controller
    public static class ProbeController {
        @ResponseBody
        @RequestMapping(value = "/auto/hello", method = RequestMethod.GET)
        public Map<String, String> hello() { return Map.of("message", "automatic MVC"); }

        @ResponseBody
        @RequestMapping(value = "/auto/number", method = RequestMethod.GET)
        public Map<String, Integer> number(@RequestParam("value") int value) {
            return Map.of("value", value);
        }

        @ResponseBody
        @RequestMapping(value = "/auto/local", method = RequestMethod.GET)
        public String localFailure() { throw new IllegalStateException("local failure"); }

        @ResponseBody
        @RequestMapping(value = "/auto/global", method = RequestMethod.GET)
        public String globalFailure() { throw new IllegalArgumentException("global failure"); }

        @ResponseBody
        @ResponseStatus(409)
        @ExceptionHandler(IllegalStateException.class)
        public Map<String, String> handleLocal() { return Map.of("handler", "local"); }
    }

    @ControllerAdvice
    public static class ProbeAdvice {
        @ResponseBody
        @ResponseStatus(422)
        @ExceptionHandler(IllegalArgumentException.class)
        public Map<String, String> handleGlobal() { return Map.of("handler", "advice"); }
    }
}
