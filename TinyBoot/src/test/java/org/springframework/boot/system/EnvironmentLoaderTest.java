package org.springframework.boot.system;

import java.util.Map;

import org.junit.Test;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.Assert.*;

public class EnvironmentLoaderTest {
    @Test
    public void loaderUsesSuppliedConversionService() {
        GenericConversionService conversionService = new GenericConversionService();
        conversionService.addConverter(new Converter<String, Port>() {
            @Override
            public Port convert(String source) { return new Port(Integer.parseInt(source)); }
        });

        StandardEnvironment environment = EnvironmentLoader.load(
            new String[]{"--server.port=9090"}, Map.of(), conversionService);

        assertEquals(new Port(9090), environment.getProperty("server.port", Port.class));
    }

    @Test
    public void existingLoaderOverloadStillProvidesDefaultConversion() {
        StandardEnvironment environment = EnvironmentLoader.load(
            new String[]{"--server.port=9090"}, null);
        assertEquals(Integer.valueOf(9090), environment.getProperty("server.port", Integer.class));
        assertEquals("fallback", environment.getProperty("tinyboot.test.missing", "fallback"));
    }

    public record Port(int value) {}
}
