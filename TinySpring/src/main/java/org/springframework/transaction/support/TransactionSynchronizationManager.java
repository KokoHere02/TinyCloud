package org.springframework.transaction.support;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * @author hch
 * @date 2026/10/9
 */
public abstract class TransactionSynchronizationManager {

	private static final ThreadLocal<Map<Object, Object>> resources =
		new ThreadLocal<>();

	public static Map<Object, Object> getResourceMap() {
		Map<Object, Object> map = resources.get();
		return (map != null ? Collections.unmodifiableMap(map) : Collections.emptyMap());
	}

	public static boolean hasResource(Object key) {
		return getResource(key) != null;
	}

	public static Object getResource(Object key) {
		Map<Object, Object> map = resources.get();
		if (map == null) {
			return null;
		}
		Object obj = map.get(key);
		if (obj instanceof ResourceHolder resourceHolder && resourceHolder.isVoid()) {
			map.remove(key);
			if (map.isEmpty()) {
				resources.remove();
			}
			return null;
		}
		return obj;
	}

	public static void bindResource(Object key, Object value) {
		if (value == null) {
			throw new IllegalArgumentException("Invalid parameter; parameter cannot be empty.");
		}
		Object oldValue = getResource(key);
		if (oldValue != null) {
			throw new IllegalArgumentException(
				"Already value [" + oldValue + "] for key [" + key + "] bound to thread");
		}
		Map<Object, Object> map = resources.get();
		if (map == null) {
			map = new HashMap<>();
			resources.set(map);
		}

		map.put(key, value);
	}

	public static Object unbindResource(Object key) {
		Object value = doUnbindResource(key);
		if (value == null) {
			throw new IllegalStateException(
				"No value for key [" + key + "] bound to thread");
		}
		return value;
	}

	public static Object unbindResourceIfPossible(Object key) {
		return doUnbindResource(key);
	}

	private static Object doUnbindResource(Object actualKey) {
		Map<Object, Object> map = resources.get();
		if (map == null) {
			return null;
		}
		Object value = map.remove(actualKey);
		// Remove entire ThreadLocal if empty...
		if (map.isEmpty()) {
			resources.remove();
		}
		// Transparently suppress a ResourceHolder that was marked as void...
		if (value instanceof ResourceHolder resourceHolder && resourceHolder.isVoid()) {
			value = null;
		}
		return value;
	}

}