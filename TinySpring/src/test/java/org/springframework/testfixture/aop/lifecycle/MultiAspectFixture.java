package org.springframework.testfixture.aop.lifecycle;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.springframework.aop.AfterReturningAdvice;
import org.springframework.aop.DefaultAdvisorAutoProxyCreator;
import org.springframework.aop.MethodBeforeAdvice;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/** Shared XML/code fixtures; each context owns its own recorder. */
public class MultiAspectFixture {
    public static class Recorder {
        public final List<String> events = new ArrayList<>();
        public int initializations;
        public int destructions;
    }

    public interface Service {
        String work();
        String plain();
        Client getClient();
    }

    public static class ServiceImpl implements Service, InitializingBean, DisposableBean {
        private Recorder recorder;
        private Client client;
        private String name;
        private boolean initialized;

        public void setRecorder(Recorder recorder) { this.recorder = recorder; }
        public void setClient(Client client) { this.client = client; }
        public void setName(String name) { this.name = name; }
        public Client getClient() { return client; }

        public void afterPropertiesSet() {
            if (recorder == null || client == null || !"earth".equals(name)) {
                throw new IllegalStateException("Properties must be injected before initialization");
            }
            initialized = true;
            recorder.initializations++;
            recorder.events.add("init");
        }

        public String work() {
            if (!initialized) {
                throw new IllegalStateException("Business method invoked before initialization");
            }
            recorder.events.add("target");
            return name;
        }

        public String plain() { return name; }

        public void destroy() {
            recorder.destructions++;
            recorder.events.add("destroy");
        }
    }

    public static class Client {
        private Service service;
        public void setService(Service service) { this.service = service; }
        public Service getService() { return service; }
    }

    public static class Before implements MethodBeforeAdvice {
        private Recorder recorder;
        public void setRecorder(Recorder recorder) { this.recorder = recorder; }
        public void before(Method method, Object[] args, Object target) {
            recorder.events.add("before");
        }
    }

    public static class Returning implements AfterReturningAdvice {
        private Recorder recorder;
        public void setRecorder(Recorder recorder) { this.recorder = recorder; }
        public void afterReturning(Object result, Method method, Object[] args, Object target) {
            recorder.events.add("return:" + result);
        }
    }

    public static class Unmatched implements MethodBeforeAdvice {
        public void before(Method method, Object[] args, Object target) {
            throw new AssertionError("Unmatched advisor must not execute");
        }
    }

    public static class TrackingCreator extends DefaultAdvisorAutoProxyCreator {
        public int earlyReferences;
        public int wraps;

        @Override
        public Object getEarlyBeanReference(Object bean, String beanName) {
            if ("service".equals(beanName)) { earlyReferences++; }
            return super.getEarlyBeanReference(bean, beanName);
        }

        @Override
        protected Object wrapIfNecessary(Object bean, String beanName) {
            if ("service".equals(beanName)) { wraps++; }
            return super.wrapIfNecessary(bean, beanName);
        }
    }
}