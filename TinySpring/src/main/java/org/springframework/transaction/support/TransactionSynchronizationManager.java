package org.springframework.transaction.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author hch
 * @date 2026/10/9
 */
public abstract class TransactionSynchronizationManager {

	private static final ThreadLocal<Map<Object, Object>> resources =
		new ThreadLocal<>();

	private static final ThreadLocal<Set<TransactionSynchronization>> synchronizations =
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

	public static void bindSynchronizedResource(Object key, Object value) {
		Set<TransactionSynchronization> synchs = synchronizations.get();
		if (synchs == null) {
			throw new IllegalStateException("Transaction synchronization is not active");
		}
		Object oldValue = bindResource(key, value);
		synchs.add(new TransactionSynchronization() {
			@Override
			public void resume() {
				doUnbindResource(key);
			}

			@Override
			public void suspend() {
				Object existingValue = bindResource(key, value);
				if (existingValue != null) {
					throw new IllegalStateException(
						"Unexpected value [" + existingValue + "] for key [" + key + "] bound on resume");
				}
			}

			@Override
			public void afterCompletion(int status) {
				doUnbindResource(key);
				if (oldValue != null) {
					bindResource(key, oldValue);
				}
			}
		});
	}

	public static Object bindResource(Object key, Object value) {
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

		return map.put(key, value);
	}

	public static Object unbindResource(Object key) {
		Object value = doUnbindResource(key);
		if (value == null) {
			throw new IllegalStateException(
				"No value for key [" + key + "] bound to thread");
		}
		return value;
	}

	//-------------------------------------------------------------------------
	// Management of transaction synchronizations
	//-------------------------------------------------------------------------

	public static boolean isSynchronizationActive() {
		return (synchronizations.get() != null);
	}

	public static void initSynchronization() throws IllegalStateException {
		if (isSynchronizationActive()) {
			throw new IllegalStateException("Cannot activate transaction synchronization - already active");
		}
		synchronizations.set(new LinkedHashSet<>());
	}

	public static void registerSynchronization(TransactionSynchronization synchronization)
		throws IllegalStateException {
		Set<TransactionSynchronization> synchs = synchronizations.get();
		if (synchs == null) {
			throw new IllegalStateException("Transaction synchronization is not active");
		}
		synchs.add(synchronization);
	}

	public static List<TransactionSynchronization> getSynchronizations() {
		Set<TransactionSynchronization> synchs = synchronizations.get();
		if (synchs == null) {
			throw new IllegalStateException("Transaction synchronization is not active");
		}

		if (synchs.isEmpty()) {
			return Collections.emptyList();
		} else if (synchs.size() == 1) {
			return Collections.singletonList(synchs.iterator().next());
		} else {
			List<TransactionSynchronization> sortSynchs = new ArrayList<>(synchs);
			return Collections.unmodifiableList(sortSynchs);
		}

	}

	public static void clearSynchronization() throws IllegalStateException {
		if (!isSynchronizationActive()) {
			throw new IllegalStateException("Cannot deactivate transaction synchronization - not active");
		}
		synchronizations.remove();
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