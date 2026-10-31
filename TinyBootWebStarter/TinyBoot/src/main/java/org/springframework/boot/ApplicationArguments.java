package org.springframework.boot;

import java.util.List;
import java.util.Set;

/**
 * @author hch
 * @date 2026/10/29
 */
public interface ApplicationArguments {
	String[] getSourceArgs();

	Set<String> getOptionNames();

	List<String> getOptionValues(String name);

	List<String> getNonOptionArgs();
}
