package org.springframework.core.io;

import java.net.URL;

/**
 * @author hch
 * @date 2026/9/11
 */
public class DefaultResourceLoader implements ResourceLoader {

	public static final String CLASSPATH_URL_PREFIX = "classpath:";

	@Override
	public Resource getResource(String classPath) {
		if (classPath.startsWith(CLASSPATH_URL_PREFIX)) {
			return new ClassPathResource(classPath.substring(CLASSPATH_URL_PREFIX.length()));
		} else {
			try {
				return new UrlResource(new URL(classPath));
			} catch (Exception e) {
				return new FileSystemResource(classPath);
			}
		}
	}

}