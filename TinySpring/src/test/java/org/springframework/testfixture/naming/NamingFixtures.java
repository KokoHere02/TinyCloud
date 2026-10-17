package org.springframework.testfixture.naming;

import org.springframework.beans.factory.FactoryBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

public class NamingFixtures {
    @Configuration("mainConfig")
    @ComponentScan
    @Import(ImportedConfig.class)
    public static class MainConfig {}

    @Configuration("importedConfig")
    public static class ImportedConfig {
        @Bean({"result", "resultAlias"})
        public Result result(URLService service) { return new Result(service); }
    }

    @Component
    public static class URLService {}

    public static class Result {
        public final URLService service;
        public Result(URLService service) { this.service = service; }
    }

    @Component("widgetFactory")
    public static class WidgetFactory implements FactoryBean<Widget> {
        private final Widget widget = new Widget();
        public Widget getObject() { return widget; }
        public Class<?> getObjectType() { return Widget.class; }
        public boolean isSingleton() { return true; }
    }

    public static class Widget {}
}
