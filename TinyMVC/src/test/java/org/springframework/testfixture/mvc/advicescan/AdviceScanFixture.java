package org.springframework.testfixture.mvc.advicescan;

import java.io.IOException;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;
import org.springframework.web.annotations.ExceptionHandler;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.servlet.ModelAndView;

/** Isolated component-scan package: no unrelated controller or advice candidates. */
public class AdviceScanFixture {
    @Component public static class ErrorMessages {
        public String describe(Exception exception) { return "请求失败：" + exception.getMessage(); }
    }
    @Controller public static class ScannedController {
        public int calls;
        public final IllegalArgumentException invalid = new IllegalArgumentException("参数无效");
        @RequestMapping("/scanned/error") public void fail() { calls++; throw invalid; }
        @RequestMapping("/scanned/view-error") public void view() throws IOException {
            calls++; throw new IOException("暂时不可用");
        }
    }
    @ControllerAdvice(value="globalErrors", order=-10) @ResponseBody
    public static class NamedAdvice {
        @Autowired private ErrorMessages messages;
        public int calls;
        public Exception seen;
        public ErrorMessages getMessages() { return messages; }
        @ExceptionHandler(IllegalArgumentException.class)
        public Map<String, Object> handle(IllegalArgumentException exception,
                HttpServletRequest request, HttpServletResponse response) {
            calls++; seen = exception;
            response.setStatus(422);
            return Map.of("message", messages.describe(exception), "path", request.getRequestURI());
        }
    }
    @ControllerAdvice public static class DefaultAdvice {
        public int calls;
        @ExceptionHandler(IOException.class)
        public ModelAndView handle(IOException exception, HttpServletResponse response) {
            calls++; response.setStatus(503);
            return new ModelAndView("errors/unavailable").addObject("message", exception.getMessage());
        }
    }
    @ControllerAdvice("   ") public static class BlankAdvice { }
    @ControllerAdvice public abstract static class AbstractAdvice { }
    public static class Plain { }
}
