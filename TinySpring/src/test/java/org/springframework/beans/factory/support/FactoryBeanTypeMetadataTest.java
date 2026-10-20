package org.springframework.beans.factory.support;

import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.config.BeanDefinition;

import static org.junit.Assert.*;

public class FactoryBeanTypeMetadataTest {
    private static int constructions;
    private final DefaultListableBeanFactory registry = new DefaultListableBeanFactory();

    @Before public void reset() { constructions = 0; }

    @Test
    public void concreteGenericProductTypeIsFoundWithoutCreatingFactoryOrProduct() {
        registry.registerBeanDefinition("product", new BeanDefinition(ProductFactory.class));
        assertTrue(registry.containsBeanDefinitionOfType(Product.class));
        assertFalse(registry.containsBeanDefinitionOfType(ProductFactory.class));
        assertFalse(registry.containsBeanDefinitionOfType(String.class));
        assertEquals(0, constructions);
        assertNull(registry.getSingleton("product", false));
    }

    @Test
    public void inheritedGenericArgumentsAreResolved() {
        registry.registerBeanDefinition("product", new BeanDefinition(InheritedFactory.class));
        assertTrue(registry.containsBeanDefinitionOfType(Product.class));
        assertEquals(0, constructions);
    }

    @Test
    public void genericBeanMethodReturnTypeIsResolvedWithoutInvokingMethod() throws Exception {
        BeanDefinition definition = new BeanDefinition(FactoryBean.class);
        definition.setFactoryMethod(Config.class.getDeclaredMethod("productFactory"));
        registry.registerBeanDefinition("product", definition);
        assertTrue(registry.containsBeanDefinitionOfType(Product.class));
        assertEquals(0, constructions);
    }

    @Test
    public void parameterizedProductsMatchTheirRawType() {
        registry.registerBeanDefinition("products", new BeanDefinition(ProductListFactory.class));
        assertTrue(registry.containsBeanDefinitionOfType(List.class));
        assertFalse(registry.containsBeanDefinitionOfType(Product.class));
        assertEquals(0, constructions);
    }

    @Test
    public void explicitProductMetadataSupportsDynamicFactories() {
        BeanDefinition definition = new BeanDefinition(GenericFactory.class);
        definition.setFactoryBeanObjectType(Product.class);
        registry.registerBeanDefinition("product", definition);
        assertTrue(registry.containsBeanDefinitionOfType(Product.class));
        assertEquals(0, constructions);
    }

    @Test
    public void unknownProductTypesAreNotMistakenForObjectOrFactoryTypes() {
        registry.registerBeanDefinition("unknown", new BeanDefinition(GenericFactory.class));
        assertFalse(registry.containsBeanDefinitionOfType(Product.class));
        assertFalse(registry.containsBeanDefinitionOfType(Object.class));
        assertFalse(registry.containsBeanDefinitionOfType(FactoryBean.class));
        assertEquals(0, constructions);
    }

    @Test
    public void ordinaryAndPrimitiveDefinitionsAreMatchedWithoutInstantiation() {
        registry.registerBeanDefinition("number", new BeanDefinition(int.class));
        assertTrue(registry.containsBeanDefinitionOfType(Integer.class));
        assertTrue(registry.containsBeanDefinitionOfType(int.class));
        assertNull(registry.getSingleton("number", false));
    }

    public static class Product {}
    public static class GenericFactory<T> implements FactoryBean<T> {
        public GenericFactory() { constructions++; }
        @Override public T getObject() { throw new AssertionError("Product must not be created"); }
        @Override public Class<?> getObjectType() { throw new AssertionError("Factory must not be consulted"); }
        @Override public boolean isSingleton() { return true; }
    }
    public static class ProductFactory extends GenericFactory<Product> {}
    public static class InheritedFactory extends ProductFactory {}
    public static class ProductListFactory extends GenericFactory<List<Product>> {}
    public static class Config {
        public FactoryBean<Product> productFactory() { throw new AssertionError("Method must not be invoked"); }
    }
}
