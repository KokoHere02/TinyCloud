package org.springframework.boot.autoconfigure;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * @author hch
 * @date 2026/10/25
 */
public class AutoConfigurationSorter {

	public List<String> sort(
		List<String> candidates,
		ClassLoader classLoader) {
		// 去重，同时保留原始发现顺序。
		List<String> names = new ArrayList<>(
			new LinkedHashSet<>(candidates)
		);

		// A -> B 表示 A 必须先于 B 处理。
		Map<String, Set<String>> edges = new LinkedHashMap<>();

		// 每个节点尚未满足的前置关系数量。
		Map<String, Integer> indegrees = new LinkedHashMap<>();

		// 用原始下标解决没有明确先后关系时的排序。
		Map<String, Integer> originalOrder = new HashMap<>();

		for (int i = 0; i < names.size(); i++) {
			String name = names.get(i);

			edges.put(name, new LinkedHashSet<>());
			indegrees.put(name, 0);
			originalOrder.put(name, i);
		}
		for (String name : names) {
			AutoConfiguration annotation =
				getAutoConfiguration(name, classLoader);

			if (annotation == null) {
				continue;
			}
			for (Class<?> target : annotation.before()) {
				addEdge(name, target.getName(), edges, indegrees);
			}

			for (String target : annotation.beforeName()) {
				addEdge(name, target.trim(), edges, indegrees);
			}

			// 当前类 after 目标类：目标类 -> 当前类。
			for (Class<?> target : annotation.after()) {
				addEdge(target.getName(), name, edges, indegrees);
			}

			for (String target : annotation.afterName()) {
				addEdge(target.trim(), name, edges, indegrees);
			}
		}
		// 同时有多个可处理节点时，优先选择原始下标较小的。
		PriorityQueue<String> ready = new PriorityQueue<>(
			(left, right) -> Integer.compare(
				originalOrder.get(left),
				originalOrder.get(right)
			)
		);
		for (String name : names) {
			if (indegrees.get(name) == 0) {
				ready.add(name);
			}
		}
		List<String> sorted = new ArrayList<>();

		while (!ready.isEmpty()) {
			String current = ready.remove();
			sorted.add(current);

			for (String next : edges.get(current)) {
				int remaining = indegrees.get(next) - 1;
				indegrees.put(next, remaining);

				if (remaining == 0) {
					ready.add(next);
				}
			}
		}

		if (sorted.size() != names.size()) {
			List<String> cycle = findCycle(edges);

			throw new IllegalStateException(
				"Auto-configuration ordering cycle detected: "
					+ String.join(" -> ", cycle)
			);
		}

		return sorted;
	}

	private AutoConfiguration getAutoConfiguration(
		String name,
		ClassLoader classLoader
	) {

		try {
			// false：加载类，但不执行静态初始化。
			Class<?> type = Class.forName(name, false, classLoader);

			return type.getAnnotation(AutoConfiguration.class);

		} catch (ClassNotFoundException | LinkageError e) {
			throw new IllegalStateException(
				"Cannot inspect auto-configuration: " + name,
				e
			);
		}
	}

	private void addEdge(
		String from,
		String to,
		Map<String, Set<String>> edges,
		Map<String, Integer> indegrees) {

		// 只约束当前候选集合中的配置，不自动导入其他类。
		if (!edges.containsKey(from) || !edges.containsKey(to)) {
			return;
		}

		// Set.add 返回 true 时才是新边，避免重复增加入度。
		if (edges.get(from).add(to)) {
			indegrees.put(to, indegrees.get(to) + 1);
		}
	}

	private List<String> findCycle(
		Map<String, Set<String>> edges) {

		// 0 / 不存在：未访问；1：正在访问；2：访问完成。
		Map<String, Integer> states = new HashMap<>();
		List<String> path = new ArrayList<>();

		for (String name : edges.keySet()) {
			List<String> cycle = visit(name, edges, states, path);

			if (!cycle.isEmpty()) {
				return cycle;
			}
		}

		return List.of();
	}

	private List<String> visit(
		String current,
		Map<String, Set<String>> edges,
		Map<String, Integer> states,
		List<String> path) {

		int state = states.getOrDefault(current, 0);

		if (state == 1) {
			// 再次遇到当前路径上的节点，截取实际循环。
			int start = path.indexOf(current);

			List<String> cycle = new ArrayList<>(
				path.subList(start, path.size())
			);

			cycle.add(current);
			return cycle;
		}

		if (state == 2) {
			return List.of();
		}

		states.put(current, 1);
		path.add(current);

		for (String next : edges.get(current)) {
			List<String> cycle = visit(next, edges, states, path);

			if (!cycle.isEmpty()) {
				return cycle;
			}
		}

		path.remove(path.size() - 1);
		states.put(current, 2);

		return List.of();
	}

}