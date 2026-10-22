package org.springframework.boot.autoconfigure.context;

import org.springframework.beans.factory.PropertyPlaceholderConfigurer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;

/**
 * @author hch
 * @date 2026/10/22
 */
@AutoConfiguration
public class PropertyPlaceholderAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean({
		PropertySourcesPlaceholderConfigurer.class,
		PropertyPlaceholderConfigurer.class
	})
	public static PropertySourcesPlaceholderConfigurer
	propertySourcesPlaceholderConfigurer() {
		return new PropertySourcesPlaceholderConfigurer();
	}
}