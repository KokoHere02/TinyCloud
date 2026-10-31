package org.springframework.boot;

/**
 * @author hch
 * @date 2026/10/29
 */
@FunctionalInterface
public interface CommandLineRunner {

	void run(String... args) throws Exception;
}
