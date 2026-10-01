package org.batis.builder.xml;

import java.io.IOException;
import java.io.InputStream;

import com.mysql.cj.jdbc.MysqlDataSource;
import org.batis.datasource.UnpooledDataSource;
import org.batis.session.Configuration;
import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.Element;
import org.dom4j.io.SAXReader;

/**
 * @author hch
 * @date 2026/9/28
 */
public class XMLConfigBuilder {

	private boolean parsed;
	protected InputStream inputStream;
	private final Configuration configuration;

	private static final String CONFIGURATION = "configuration";
	private static final String DATASOURCE = "dataSource";
	private static final String DRIVER = "driver";
	private static final String URL = "url";
	private static final String USERNAME = "username";
	private static final String PASSWORD = "password";
	private static final String NAME = "name";
	private static final String VALUE = "value";
	private static final String MAPPERS = "mappers";
	private static final String RESOURCE = "resource";
	private static final String MAPPER = "mapper";
	private static final String PROPERTY = "property";

	public XMLConfigBuilder(InputStream inputStream, Configuration configuration) {
		this.inputStream = inputStream;
		this.parsed = false;
		this.configuration = configuration;
	}

	public Configuration parse() {
		if (parsed) {
			throw new IllegalArgumentException("Each XMLConfigBuilder can only be used once.");
		}
		parsed = true;
		parseConfiguration();
		return configuration;
	}

	private void parseConfiguration() {
		SAXReader reader = new SAXReader();
		Document document = null;
		try {
			document = reader.read(inputStream);
		} catch (DocumentException e) {
			throw new RuntimeException(e);
		}
		Element configurate = document.getRootElement();
		if (configurate == null || !CONFIGURATION.equals(configurate.getName())) {
			throw new IllegalArgumentException("Root element must be <configuration>");
		}
		parseDataSource(configurate);

		parseMappers(configurate);
	}

	private void parseDataSource(Element configurate) {
		Element datasource = configurate.element(DATASOURCE);
		if (datasource == null) {
			throw new NullPointerException("The value of datasource attribute can not be empty or null");
		}
		UnpooledDataSource dataSource = new UnpooledDataSource();
		for (Element property : datasource.elements()) {
			if (!PROPERTY.equals(property.getName())) {
				throw new IllegalArgumentException("Root element must be <property>");
			}
			String name = property.attributeValue(NAME);
			String value = property.attributeValue(VALUE);
			if (DRIVER.equals(name)) {
				dataSource.setDriver(value);
			} else if (URL.equals(name)) {
				if (value == null || value.isBlank()) {
					throw new IllegalArgumentException("DataSource url must not be empty");
				}
				dataSource.setUrl(value);
			} else if (USERNAME.equals(name)) {
				if (value == null || value.isBlank()) {
					throw new IllegalArgumentException(
						"DataSource username must not be empty");
				}
				dataSource.setUsername(value);
			} else if (PASSWORD.equals(name)) {
				dataSource.setPassword(value);
			}
		}
		if (dataSource.getUsername() == null || dataSource.getUrl() == null) {
			throw new IllegalArgumentException("DataSource username or url must not be empty");
		}
		configuration.setDataSource(dataSource);
	}

	private void parseMappers(Element configurate) {
		Element mappers = configurate.element(MAPPERS);
		if (mappers == null) {
			throw new NullPointerException("The value of mappers attribute can not be empty or null");
		}
		for (Element mapper : mappers.elements()) {
			if (!mapper.getName().equals(MAPPER)) {
				throw new IllegalArgumentException(
					"Unsupported mappers element: " + mapper.getName());
			}
			String resource = mapper.attributeValue(RESOURCE);
			if (resource == null || resource.trim().isEmpty()) {
				throw new NullPointerException("The value of resource attribute can not be empty or null");
			}
			loadMapper(resource.trim());
		}
	}

	private void loadMapper(String resource) {
		ClassLoader classLoader = this.getClass().getClassLoader();
		try (InputStream input = classLoader.getResourceAsStream(resource)) {
			if (input == null) {
				throw new IllegalArgumentException(
					"Mapper resource not found: " + resource);
			}
			new XMLMapperBuilder(configuration, input).parse();
		} catch (IOException e) {
			throw new RuntimeException(
				"Failed to close mapper resource: " + resource, e);
		}
	}

}