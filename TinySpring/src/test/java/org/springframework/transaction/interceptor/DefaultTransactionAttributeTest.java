package org.springframework.transaction.interceptor;

import java.io.IOException;
import java.sql.SQLException;

import org.junit.Test;

import static org.junit.Assert.*;

public class DefaultTransactionAttributeTest {
	@Test
	public void noArgumentConstructorUsesDefaultRollbackPolicy() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute();
		assertTrue(attribute.rollbackOn(new IllegalStateException()));
		assertTrue(attribute.rollbackOn(new AssertionError()));
		assertFalse(attribute.rollbackOn(new IOException()));
	}

	@Test
	public void emptyRulesUseDefaultRollbackPolicy() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(rules(), rules());
		assertTrue(attribute.rollbackOn(new RuntimeException()));
		assertTrue(attribute.rollbackOn(new Error()));
		assertFalse(attribute.rollbackOn(new Exception()));
	}

	@Test
	public void rollbackRuleMatchesCheckedExceptionSubclasses() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(rules(Exception.class), rules());
		assertTrue(attribute.rollbackOn(new IOException()));
		assertTrue(attribute.rollbackOn(new SQLException()));
	}

	@Test
	public void noRollbackRuleOverridesDefaultForMatchingUncheckedExceptions() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(rules(), rules(RuntimeException.class));
		assertFalse(attribute.rollbackOn(new IllegalArgumentException()));
		assertTrue(attribute.rollbackOn(new AssertionError()));
		assertFalse(attribute.rollbackOn(new IOException()));
	}

	@Test
	public void moreSpecificNoRollbackRuleWins() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(
			rules(Exception.class), rules(BusinessException.class));
		assertFalse(attribute.rollbackOn(new SpecializedBusinessException()));
		assertTrue(attribute.rollbackOn(new IOException()));
	}

	@Test
	public void moreSpecificRollbackRuleWinsRegardlessOfArrayOrder() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(
			rules(Throwable.class, SpecializedBusinessException.class), rules(BusinessException.class));
		assertTrue(attribute.rollbackOn(new SpecializedBusinessException()));
		assertFalse(attribute.rollbackOn(new BusinessException()));
	}

	@Test
	public void equalSpecificityPrefersNoRollback() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(
			rules(BusinessException.class), rules(BusinessException.class));
		assertFalse(attribute.rollbackOn(new SpecializedBusinessException()));
	}

	@Test
	public void unmatchedRulesFallBackToDefaultsAndDoNotInspectCauses() {
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(
			rules(IOException.class), rules(BusinessException.class));
		assertTrue(attribute.rollbackOn(new IllegalStateException()));
		assertTrue(attribute.rollbackOn(new AssertionError()));
		assertFalse(attribute.rollbackOn(new SQLException()));
		assertFalse(attribute.rollbackOn(new Exception(new IOException())));
	}

	@Test
	public void callerCannotChangeRulesAfterConstruction() {
		Class<? extends Throwable>[] rollbackRules = rules(IOException.class);
		Class<? extends Throwable>[] noRollbackRules = rules(BusinessException.class);
		DefaultTransactionAttribute attribute = new DefaultTransactionAttribute(rollbackRules, noRollbackRules);
		rollbackRules[0] = SQLException.class;
		noRollbackRules[0] = IllegalStateException.class;
		assertTrue(attribute.rollbackOn(new IOException()));
		assertFalse(attribute.rollbackOn(new BusinessException()));
		assertTrue(attribute.rollbackOn(new IllegalStateException()));
	}

	@SafeVarargs
	private static Class<? extends Throwable>[] rules(Class<? extends Throwable>... types) {
		return types;
	}

	private static class BusinessException extends RuntimeException {
	}

	private static class SpecializedBusinessException extends BusinessException {
	}
}
