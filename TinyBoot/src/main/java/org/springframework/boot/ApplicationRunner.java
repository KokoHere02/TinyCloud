package org.springframework.boot;

/**
 * @author hch
 * @date 2026/10/29
 */
@FunctionalInterface
public interface ApplicationRunner {

	void run(ApplicationArguments args) throws Exception;
}