package org.springframework.boot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author hch
 * @date 2026/10/29
 */
public class DefaultApplicationArguments implements ApplicationArguments{

	private final String[] sourceArgs;
	private final Map<String, List<String>> options;
	private final List<String> nonOptionArgs;

	public DefaultApplicationArguments(String... args) {
		this.sourceArgs = args.clone();

		Map<String, List<String>> parsedOptions = new LinkedHashMap<>();
		List<String> parsedNonOptions = new ArrayList<>();
		for (String arg : sourceArgs) {
			if (!arg.startsWith("--")) {
				parsedNonOptions.add(arg);
				continue;
			}
			int separator = arg.indexOf('=');
			if (separator <= 2) {
				throw new IllegalArgumentException(
					"Invalid command line argument: " + arg
				);
			}

			String name = arg.substring(2, separator);
			String value = arg.substring(separator + 1);
			parsedOptions.computeIfAbsent(
				name, key -> new ArrayList<>()
			).add(value);
		}
		Map<String, List<String>> immutableOptions =
			new LinkedHashMap<>();
		parsedOptions.forEach((name, values) -> immutableOptions.put(name, List.copyOf(values)));

		this.options = Collections.unmodifiableMap(immutableOptions);
		this.nonOptionArgs = List.copyOf(parsedNonOptions);
	}

	@Override
	public String[] getSourceArgs() {
		return sourceArgs.clone();
	}

	@Override
	public Set<String> getOptionNames() {
		return options.keySet();
	}

	@Override
	public List<String> getOptionValues(String name) {
		return options.getOrDefault(name, List.of());
	}

	@Override
	public List<String> getNonOptionArgs() {
		return nonOptionArgs;
	}

}