package org.springframework.context.annotation;

/** The earliest lifecycle stage at which a condition has enough metadata to run. */
public enum ConditionPhase {
    PARSE_CONFIGURATION,
    REGISTER_BEAN
}
