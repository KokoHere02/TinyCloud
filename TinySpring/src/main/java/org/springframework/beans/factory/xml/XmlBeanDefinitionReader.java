package org.springframework.beans.factory.xml;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.Element;
import org.dom4j.io.SAXReader;

import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.AbstractBeanDefinitionReader;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * @author hch
 * @date 2026/9/12
 */
public class XmlBeanDefinitionReader extends AbstractBeanDefinitionReader {

	public static final String CLASS_ATTRIBUTE = "class";
	public static final String NAME_ATTRIBUTE = "name";
	public static final String PROPERTY_ELEMENT = "property";
	public static final String ID_ATTRIBUTE = "id";
	public static final String BEAN_ELEMENT = "bean";
	public static final String VALUE_ATTRIBUTE = "value";
	public static final String REF_ATTRIBUTE = "ref";
	public static final String INIT_METHOD_ATTRIBUTE = "init-method";
	public static final String DESTROY_METHOD_ATTRIBUTE = "destroy-method";
	public static final String SCOPE_ATTRIBUTE = "scope";
	public static final String LAZYINIT_ATTRIBUTE = "lazyInit";
	public static final String BASE_PACKAGE_ATTRIBUTE = "base-package";
	public static final String COMPONENT_SCAN_ELEMENT = "component-scan";


	public XmlBeanDefinitionReader(BeanDefinitionRegistry registry) {
		super(registry);
	}

	public XmlBeanDefinitionReader(BeanDefinitionRegistry registry, ResourceLoader resourceLoader) {
		super(resourceLoader, registry);
	}

	@Override
	public void loadBeanDefinitions(Resource resource) throws BeansException {
		try {
			InputStream inputStream = resource.getInputStream();
			loadBeanDefinitions(inputStream);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	@Override
	public void loadBeanDefinitions(String location) throws BeansException {
		ResourceLoader resourceLoader = getResourceLoader();
		Resource resource = resourceLoader.getResource(location);
		loadBeanDefinitions(resource);
	}


	private void loadBeanDefinitions(InputStream stream) {
		SAXReader reader = new SAXReader();
		Document document = null;
		try {
			document = reader.read(stream);
		} catch (DocumentException e) {
			throw new RuntimeException(e);
		}

		Element root = document.getRootElement();
		Element componentScan = root.element(COMPONENT_SCAN_ELEMENT);
		if (componentScan != null) {
			String scanPath = componentScan.attributeValue(BASE_PACKAGE_ATTRIBUTE);
			if (StringUtils.isBlank(scanPath)) {
				throw new BeansException("The value of base-package attribute can not be empty or null");
			}
			sacnPackage(scanPath);
		}

		List<Element> elements = root.elements(BEAN_ELEMENT);
		for (Element bean : elements) {
			String beanId = bean.attributeValue(ID_ATTRIBUTE);
			String beanName = bean.attributeValue(NAME_ATTRIBUTE);
			String className = bean.attributeValue(CLASS_ATTRIBUTE);
			String beanInitMethod = bean.attributeValue(INIT_METHOD_ATTRIBUTE);
			String beanDestroy = bean.attributeValue(DESTROY_METHOD_ATTRIBUTE);
			String beanScope = bean.attributeValue(SCOPE_ATTRIBUTE);
			String beanLazy = bean.attributeValue(LAZYINIT_ATTRIBUTE);
			Class<?> clazz;

			try {
				clazz = Class.forName(className);
			} catch (ClassNotFoundException e) {
				throw new BeansException("Cannot find class [" + className + "]");
			}
			beanName = StringUtils.isBlank(beanId) ? beanName : beanId;
			if (StringUtils.isBlank(beanName)) {
				int index = 0;
				do {
					beanName = className + "#" + index++;
				} while (getRegistry().containsBeanDefinition(beanName));
			}

			BeanDefinition beanDefinition = new BeanDefinition(clazz);
			beanDefinition.setLazyInit(Boolean.parseBoolean(beanLazy));
			beanDefinition.setInitMethodName(beanInitMethod);
			beanDefinition.setDestroyMethodName(beanDestroy);

			if (StringUtils.isNoneBlank(beanScope)) {
				beanDefinition.setScope(beanScope);
			}

			List<Element> propertyList = bean.elements(PROPERTY_ELEMENT);
			for (Element property : propertyList) {
				String propertyNameAttribute = property.attributeValue(NAME_ATTRIBUTE);
				String propertyValueAttribute = property.attributeValue(VALUE_ATTRIBUTE);
				String propertyRefAttribute = property.attributeValue(REF_ATTRIBUTE);

				if (StringUtils.isBlank(propertyNameAttribute)) {
					throw new BeansException("The name attribute cannot be null or empty");
				}
				Object value = propertyValueAttribute;
				if (StringUtils.isNotBlank(propertyRefAttribute)) {
					value = new BeanReference(propertyRefAttribute);
				}

				PropertyValue propertyValue = new PropertyValue(propertyNameAttribute, value);
				beanDefinition.getPropertyValues().addPropertyValue(propertyValue);
			}
			if (getRegistry().containsBeanDefinition(beanName)) {
				throw new BeansException("Duplicate beanName[" + beanName + "] is not allowed");
			}
			getRegistry().registerBeanDefinition(beanName, beanDefinition);
		}

	}
	private void sacnPackage(String scanPath) {
		String[] basePackages = scanPath.split(",");
		ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner(getRegistry());
		scanner.doScan(basePackages);
	}

}
