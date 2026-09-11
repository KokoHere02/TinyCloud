package org.springframework.core.io;

/**
 * @author hch
 * @date 2026/9/11
 */
public interface ResourceLoader {

	Resource getResource(String classPath);
}
