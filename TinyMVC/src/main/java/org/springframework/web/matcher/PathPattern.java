package org.springframework.web.matcher;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * @author hch
 * @date 2026/10/4
 */
public class PathPattern {

	private final String[] segments;
	private final Set<String> variableNames = new HashSet<>();
	private final String structure;
	private final int literalCount;

	public PathPattern(String pattern) {
		this.segments = pattern.split("/", -1);
		String[] structureSegments = segments.clone();
		int literals = 0;
		for (int i = 0; i < segments.length; i++) {
			String segment = segments[i];
			if (segment.contains("{") || segment.contains("}")) {
				if (!segment.matches("\\{[a-zA-Z_][a-zA-Z0-9_]*\\}")) {
					throw new IllegalArgumentException(
						"Invalid path variable segment: " + segment
					);
				}
				String name = variableName(segment);

				if (!variableNames.add(name)) {
					throw new IllegalArgumentException(
						"Duplicate path variable: " + name
					);
				}
				structureSegments[i] = "{}";
			} else if (!segment.isEmpty()) {
				literals++;
			}
		}
		this.structure = String.join("/", structureSegments);
		this.literalCount = literals;
	}

	public Map<String, String> matchAndExtract(String path) {
		String[] actualSegments = path.split("/", -1);
		if (segments.length != actualSegments.length) {
			return null;
		}
		Map<String, String> variables = new LinkedHashMap<>();
		for (int i = 0; i < segments.length; i++) {
			String expected = segments[i];
			String actual = actualSegments[i];
			if (expected.startsWith("{")) {
				if (actual.isEmpty()) {
					return null;
				}
				variables.put(variableName(expected), actual);
			} else if (!expected.equals(actual)) {
				return null;
			}
		}
		return Map.copyOf(variables);
	}

	private String variableName(String segment) {
		return segment.substring(1, segment.length() - 1);
	}

	public Set<String> getVariableNames() {
		return variableNames;
	}

	public boolean hasVariable(String name) {
		return variableNames.contains(name);
	}

	public String getStructure() {
		return structure;
	}

	public int getLiteralCount() {
		return literalCount;
	}

}