package org.springframework.boot.autoconfigure;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Configuration;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Configuration
public @interface AutoConfiguration {

	Class<?>[] before() default {};

	Class<?>[] after() default {};

	String[] beforeName() default {};

	String[] afterName() default {};
}
