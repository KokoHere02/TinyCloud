package org.batis.builder.xml;

import org.batis.exception.PersistenceException;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.batis.mapping.MappedStatement;
import org.batis.mapping.ResultMap;
import org.batis.mapping.ResultMapping;
import org.batis.mapping.SqlCommandType;
import org.batis.mapping.SqlSource;
import org.batis.scripting.xmltags.XMLScriptBuilder;
import org.batis.session.Configuration;
import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.Element;
import org.dom4j.io.SAXReader;

/**
 * @author hch
 * @date 2026/9/28
 */
public class XMLMapperBuilder {

	protected final Configuration configuration;
	protected InputStream inputStream;

	public static final String MAPPER = "mapper";
	public static final String NAMESPACE = "namespace";
	public static final String RESULT_TYPE = "resultType";
	public static final String INSERT = "insert";
	public static final String SELECT = "select";
	public static final String DELETE = "delete";
	public static final String UPDATE = "update";
	public static final String ID = "id";

	public XMLMapperBuilder(Configuration configuration, InputStream inputStream) {
		this.configuration = configuration;
		this.inputStream = inputStream;
	}

	public void parse() {
		readMapperXml(inputStream);
	}

	private void readMapperXml(InputStream stream) {
		SAXReader reader = new SAXReader();
		Document document = null;
		try {
			document = reader.read(stream);
		} catch (DocumentException e) {
			throw new PersistenceException("Could not parse Mapper XML", e);
		}
		Element mapper = document.getRootElement();
		if (mapper == null || !MAPPER.equals(mapper.getName())) {
			throw new IllegalArgumentException("Root element must be <mapper>");
		}
		String namespace = mapper.attributeValue(NAMESPACE);
		if (namespace == null || namespace.trim().isEmpty()) {
			throw new NullPointerException("The value of namespace attribute can not be empty or null");
		}
		namespace = namespace.trim();

		parseResultMaps(mapper, namespace);
		parseStatements(mapper, namespace);
		loadMapperByNamespace(namespace);
	}

	private void parseResultMaps(Element mapper, String namespace) {
		for (Element element : mapper.elements("resultMap")) {
			String typeName = element.getName();
			String id = element.attributeValue(ID);
			if (id == null || id.isBlank() || typeName == null || typeName.isBlank()) {
				throw new IllegalArgumentException(
					"resultMap requires id and type");
			}
			Class<?> type = formClass(typeName);
			List<ResultMapping> mappings = new ArrayList<>();
			for (Element child : element.elements()) {
				if (!"id".equals(child.getName())
					&& !"result".equals(child.getName())) {
					throw new IllegalArgumentException(
						"Unsupported resultMap element: " + child.getName());
				}
				String column = child.attributeValue("column");
				String property = child.attributeValue("property");
				if (column == null || column.isBlank()
					|| property == null || property.isBlank()) {
					throw new IllegalArgumentException(
						"Result mapping requires column and property");
				}
				mappings.add(new ResultMapping(
					column.trim(), property.trim()));
			}
			ResultMap resultMap = new ResultMap(
				namespace + "." + id.trim(),
				type,
				mappings
			);
			configuration.addResultMap(resultMap);
		}
	}

	private void parseStatements(Element mapper, String namespace) {
		for (Element element : mapper.elements()) {
			String name = element.getName();
			String id = element.attributeValue(ID);
			if ("resultMap".equals(name)) {
				continue; // 第一遍已经处理了
			}

			if (name == null || name.trim().isEmpty()) {
				throw new NullPointerException("The elementName of mapper value can not be empty or null");
			}

			switch (element.getName()) {
				case SELECT -> configuration.addMappedStatement(
					builderMappedStatement(namespace, id, element, SqlCommandType.SELECT)
				);
				case INSERT -> configuration.addMappedStatement(
					builderMappedStatement(namespace, id, element, SqlCommandType.INSERT)
				);
				case UPDATE -> configuration.addMappedStatement(
					builderMappedStatement(namespace, id, element, SqlCommandType.UPDATE)
				);
				case DELETE -> configuration.addMappedStatement(
					builderMappedStatement(namespace, id, element, SqlCommandType.DELETE)
				);
				default -> throw new IllegalArgumentException(
					"Unsupported mapper element: " + element.getName());
			};
		}
	}

	private void loadMapperByNamespace(String namespace) {
		try {
			Class<?> mapperType = getClass().getClassLoader()
				.loadClass(namespace);

			if (!mapperType.isInterface()) {
				throw new IllegalArgumentException(
					"Mapper must be an interface: " + namespace);
			}

			if (!configuration.hasMapper(mapperType)) {
				configuration.addMapper(mapperType);
			}

		} catch (ClassNotFoundException e) {
			throw new IllegalArgumentException(
				"Mapper interface not found: " + namespace, e);
		}
	}

	private MappedStatement builderMappedStatement(
		String namespace,
		String id,
		Element element,
		SqlCommandType commandType
	) {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("Statement id must not be empty");
		}
		id = id.trim();
		String statementId =  namespace + "." + id;

		Class<?> resultType = null;
		String keyProperty = null;
		boolean generatedKeys = false;
		if (commandType == SqlCommandType.SELECT) {
			String typeName = element.attributeValue(RESULT_TYPE);
			if (typeName == null || typeName.isBlank()) {
				throw new IllegalArgumentException(
					"Missing resultType: " + statementId);
			}
			resultType = formClass(typeName.trim());
		} else if (commandType == SqlCommandType.INSERT) {
			keyProperty = element.attributeValue("keyProperty");
			generatedKeys = Boolean.parseBoolean(
				element.attributeValue("useGeneratedKeys")
			);;
		}
		SqlSource sqlSource = new XMLScriptBuilder().parseScriptNode(element);
		MappedStatement statement = new MappedStatement(
			statementId,
			sqlSource,
			resultType,
			commandType
		);
		statement.setKeyProperty(keyProperty);
		statement.setUseGeneratedKeys(generatedKeys);
		return statement;
	}

	private Class<?> formClass(String clazz) {
		try {
			return Class.forName(clazz);
		} catch (ClassNotFoundException e) {
			throw new PersistenceException("Could not load mapped class " + clazz, e);
		}
	}

}
