package org.springframework.context.annotation;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.core.env.Environment;

public interface ConditionContext {

    Environment getEnvironment();

    ClassLoader getClassLoader();

    BeanDefinitionRegistry getRegistry();
}