package org.springframework.batis.mapper;

import java.util.UUID;
import org.batis.annotations.Select;
import org.batis.session.Configuration;
import org.batis.session.SqlSessionFactory;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.spring.SqlSessionTemplate;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class MapperFactoryBeanTest {
    private SqlSessionFactory factory;

    @Before
    public void setUp() {
        factory = createFactory();
    }

    @Test
    public void factoryOnlyCreatesWorkingDefaultTemplateAtInitialization() throws Exception {
        MapperFactoryBean<FirstMapper> bean = new MapperFactoryBean<>(FirstMapper.class);
        bean.setSqlSessionFactory(factory);
        assertFalse(factory.getConfiguration().hasMapper(FirstMapper.class));
        bean.afterPropertiesSet();
        assertEquals(1, bean.getObject().one());
    }

    @Test
    public void templateOnlyUsesItsFactoryAndPreservesCustomTemplate() throws Exception {
        TrackingTemplate template = new TrackingTemplate(factory);
        MapperFactoryBean<FirstMapper> bean = new MapperFactoryBean<>(FirstMapper.class);
        bean.setSqlSessionTemplate(template);
        bean.afterPropertiesSet();
        assertTrue(factory.getConfiguration().hasMapper(FirstMapper.class));
        assertEquals(1, bean.getObject().one());
        assertEquals(1, template.mapperRequests);
    }

    @Test
    public void settingFactoryAfterTemplateDoesNotReplaceCustomTemplate() throws Exception {
        assertCompatibleConfiguration(true);
    }

    @Test
    public void settingTemplateAfterFactoryPreservesCustomTemplate() throws Exception {
        assertCompatibleConfiguration(false);
    }

    private void assertCompatibleConfiguration(boolean templateFirst) throws Exception {
        TrackingTemplate template = new TrackingTemplate(factory);
        MapperFactoryBean<FirstMapper> bean = configuredBean(template, factory, templateFirst);
        bean.afterPropertiesSet();
        bean.afterPropertiesSet(); // Reinitialization must preserve the template too.
        assertEquals(1, bean.getObject().one());
        assertEquals(1, template.mapperRequests);
    }

    @Test
    public void conflictingFactoriesAreRejectedForBothSetterOrders() {
        for (boolean templateFirst : new boolean[]{false, true}) {
            SqlSessionFactory otherFactory = createFactory();
            TrackingTemplate template = new TrackingTemplate(factory);
            MapperFactoryBean<FirstMapper> bean = configuredBean(template, otherFactory, templateFirst);
            BeansException error = assertThrows(BeansException.class, bean::afterPropertiesSet);
            assertTrue(error.getMessage().contains("same SqlSessionFactory"));
            assertTrue(error.getMessage().contains(FirstMapper.class.getName()));
            assertFalse(factory.getConfiguration().hasMapper(FirstMapper.class));
            assertFalse(otherFactory.getConfiguration().hasMapper(FirstMapper.class));
            assertEquals(0, template.mapperRequests);
        }
    }

    @Test
    public void multipleMapperFactoriesCanShareOneTemplate() throws Exception {
        TrackingTemplate template = new TrackingTemplate(factory);
        MapperFactoryBean<FirstMapper> first = new MapperFactoryBean<>(FirstMapper.class);
        MapperFactoryBean<SecondMapper> second = new MapperFactoryBean<>(SecondMapper.class);
        first.setSqlSessionTemplate(template);
        second.setSqlSessionTemplate(template);
        first.afterPropertiesSet();
        second.afterPropertiesSet();
        assertEquals(1, first.getObject().one());
        assertEquals(2, second.getObject().two());
        assertEquals(2, template.mapperRequests);
    }

    @Test
    public void missingFactoryAndTemplateFailDuringInitialization() {
        MapperFactoryBean<FirstMapper> bean = new MapperFactoryBean<>(FirstMapper.class);
        BeansException error = assertThrows(BeansException.class, bean::afterPropertiesSet);
        assertTrue(error.getMessage().contains("sqlSessionFactory"));
        assertTrue(error.getMessage().contains("sqlSessionTemplate"));
    }

    @Test
    public void missingMapperInterfaceFailsBeforeMapperRegistration() {
        MapperFactoryBean<?> bean = new MapperFactoryBean<>();
        bean.setSqlSessionFactory(factory);
        BeansException error = assertThrows(BeansException.class, bean::afterPropertiesSet);
        assertEquals("Property 'mapperInterface' is required", error.getMessage());
        assertFalse(factory.getConfiguration().hasMapper(FirstMapper.class));
    }

    @Test
    public void ordinaryClassAndAnnotationAreRejectedAsMapperInterfaces() {
        for (Class<?> type : new Class<?>[]{String.class, Select.class}) {
            MapperFactoryBean<?> bean = new MapperFactoryBean<>(type);
            bean.setSqlSessionFactory(factory);
            BeansException error = assertThrows(BeansException.class, bean::afterPropertiesSet);
            assertTrue(error.getMessage().contains("must be a Mapper interface"));
            assertTrue(error.getMessage().contains(type.getName()));
            assertFalse(factory.getConfiguration().hasMapper(type));
        }
    }

    @Test
    public void templateWithoutFactoryIsRejectedBeforeRegisteringMapper() {
        SqlSessionTemplate invalidTemplate = new SqlSessionTemplate(factory) {
            @Override
            public SqlSessionFactory getSqlSessionFactory() { return null; }
        };
        MapperFactoryBean<FirstMapper> bean = new MapperFactoryBean<>(FirstMapper.class);
        bean.setSqlSessionTemplate(invalidTemplate);
        BeansException error = assertThrows(BeansException.class, bean::afterPropertiesSet);
        assertTrue(error.getMessage().contains("sqlSessionTemplate"));
        assertTrue(error.getMessage().contains("must reference a SqlSessionFactory"));
        assertFalse(factory.getConfiguration().hasMapper(FirstMapper.class));
    }

    @Test
    public void containerInitializationRejectsMissingMapperDependencies() {
        var registry = new DefaultListableBeanFactory();
        var definition = new BeanDefinition(MapperFactoryBean.class);
        definition.getPropertyValues().addPropertyValue(new PropertyValue("mapperInterface", FirstMapper.class));
        registry.registerBeanDefinition("invalidMapper", definition);
        BeansException error = assertThrows(BeansException.class, registry::preInstantiateSingletons);
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        assertTrue(cause.getMessage().contains("sqlSessionFactory"));
        assertTrue(cause.getMessage().contains(FirstMapper.class.getName()));
        assertNull(registry.getSingleton("invalidMapper", false));
    }

    private MapperFactoryBean<FirstMapper> configuredBean(SqlSessionTemplate template,
            SqlSessionFactory factory, boolean templateFirst) {
        MapperFactoryBean<FirstMapper> bean = new MapperFactoryBean<>(FirstMapper.class);
        if (templateFirst) {
            bean.setSqlSessionTemplate(template);
            bean.setSqlSessionFactory(factory);
        } else {
            bean.setSqlSessionFactory(factory);
            bean.setSqlSessionTemplate(template);
        }
        return bean;
    }

    private SqlSessionFactory createFactory() {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:mapper_factory_" + UUID.randomUUID());
        Configuration configuration = new Configuration();
        configuration.setDataSource(source);
        return new DefaultSqlSessionFactory(configuration);
    }

    public interface FirstMapper {
        @Select("SELECT 1") int one();
    }

    public interface SecondMapper {
        @Select("SELECT 2") int two();
    }

    private static class TrackingTemplate extends SqlSessionTemplate {
        private int mapperRequests;
        TrackingTemplate(SqlSessionFactory factory) { super(factory); }
        @Override
        public <T> T getMapper(Class<T> type) {
            mapperRequests++;
            return super.getMapper(type);
        }
    }
}
