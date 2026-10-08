package org.batis.builder.xml;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.batis.session.Configuration;
import org.batis.session.SqlSessionFactory;
import org.batis.session.SqlSessionFactoryBuilder;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;

import static org.junit.Assert.*;

public class XMLConfigBuilderTest {

	@Test
	public void emptyConfigurationAllowsDataSourceInjectionAfterParsing() throws Exception {
		Configuration configuration = new Configuration();
		assertSame(configuration, parse(configuration, "<configuration/>"));
		assertNull(configuration.getDataSource());
		JdbcDataSource dataSource = new JdbcDataSource();
		configuration.setDataSource(dataSource);
		SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);
		assertSame(dataSource, factory.getConfiguration().getDataSource());
	}

	@Test
	public void missingDataSourcePreservesInjectedDataSourceAndLoadsMappers() throws Exception {
		Configuration configuration = new Configuration();
		JdbcDataSource dataSource = new JdbcDataSource();
		configuration.setDataSource(dataSource);
		parse(configuration, """
			<configuration>
			    <mappers>
			        <mapper resource="mapper/DataSourceMapper.xml"/>
			    </mappers>
			</configuration>
			""");
		assertSame(dataSource, configuration.getDataSource());
		assertTrue(configuration.hasMapper(XMLDataSourceTest.DataSourceMapper.class));
		assertNotNull(configuration.getMappedStatement(
			XMLDataSourceTest.DataSourceMapper.class.getName() + ".findName"));
		assertSame(configuration, new SqlSessionFactoryBuilder().build(configuration).getConfiguration());
	}

	@Test
	public void missingMappersStillAllowsFactoryCreationFromXml() throws Exception {
		String xml = """
			<configuration>
			    <dataSource>
			        <property name="url" value="jdbc:h2:mem:optional_mappers"/>
			        <property name="username" value="sa"/>
			    </dataSource>
			</configuration>
			""";
		try (ByteArrayInputStream input = input(xml)) {
			SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(input);
			assertNotNull(factory.getConfiguration().getDataSource());
		}
	}

	@Test
	public void factoryCreationStillRequiresDataSource() throws Exception {
		try (ByteArrayInputStream input = input("<configuration/>")) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> new SqlSessionFactoryBuilder().build(input));
			assertEquals("DataSource must be configured", error.getMessage());
		}
	}

	@Test
	public void presentButInvalidDataSourceIsRejected() {
		assertThrows(IllegalArgumentException.class,
			() -> parse(new Configuration(), "<configuration><dataSource/></configuration>"));
	}

	@Test
	public void presentButInvalidMapperEntryIsRejected() {
		assertThrows(IllegalArgumentException.class,
			() -> parse(new Configuration(),
				"<configuration><mappers><invalid/></mappers></configuration>"));
	}

	@Test
	public void wrongConfigurationRootIsRejected() {
		assertThrows(IllegalArgumentException.class,
			() -> parse(new Configuration(), "<mapper/>"));
	}

	private Configuration parse(Configuration configuration, String xml) throws Exception {
		try (ByteArrayInputStream input = input(xml)) {
			return new XMLConfigBuilder(input, configuration).parse();
		}
	}

	private ByteArrayInputStream input(String xml) {
		return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
	}
}
