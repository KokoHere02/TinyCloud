package org.batis.builder.xml;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.batis.annotations.Select;
import org.batis.mapping.MappedStatement;
import org.batis.session.Configuration;
import org.dom4j.DocumentException;
import org.junit.Test;

import static org.junit.Assert.*;

public class XMLMapperValidationTest {

	public interface XmlOnlyMapper {
		Long find();
	}

	public interface AnnotatedMapper {
		@Select("SELECT 1")
		Integer find();
	}

	@Test
	public void testTrimsNamespaceIdAndResultType() throws Exception {
		Configuration configuration = new Configuration();
		String namespace = XmlOnlyMapper.class.getName();
		parse(configuration, "<mapper namespace=' " + namespace
			+ " '><select id=' find ' resultType=' java.lang.Long '>SELECT 1</select></mapper>");
		MappedStatement statement = configuration.getMappedStatement(namespace + ".find");
		assertNotNull(statement);
		assertEquals(Long.class, statement.getResultType());
		assertTrue(configuration.hasMapper(XmlOnlyMapper.class));
	}

	@Test
	public void testRejectsWrongRoot() {
		assertInvalid("<configuration namespace='example.Mapper'/>", "Root element");
	}

	@Test
	public void testRejectsMissingAndBlankNamespace() {
		assertInvalid("<mapper/>", "namespace");
		assertInvalid("<mapper namespace='   '/>", "namespace");
	}

	@Test
	public void testRejectsMissingAndBlankIdForEveryCommand() {
		for (String tag : new String[]{"select", "insert", "update", "delete"}) {
			assertInvalid(mapper("<" + tag + ">SELECT 1</" + tag + ">"), "Statement id");
			assertInvalid(mapper("<" + tag + " id='   '>SELECT 1</" + tag + ">"), "Statement id");
		}
	}

	@Test
	public void testRejectsMissingAndBlankSelectResultType() {
		assertInvalid(mapper("<select id='find'>SELECT 1</select>"), "Missing resultType: example.Mapper.find");
		assertInvalid(mapper("<select id='find' resultType=' '>SELECT 1</select>"), "Missing resultType");
	}

	@Test
	public void testInvalidResultClassPreservesCause() {
		RuntimeException error = assertThrows(RuntimeException.class,
			() -> parse(new Configuration(), mapper("<select id='find' resultType='missing.Result'>SELECT 1</select>")));
		assertTrue(error.getCause() instanceof ClassNotFoundException);
		assertTrue(error.getCause().getMessage().contains("missing.Result"));
	}

	@Test
	public void testRejectsUnknownStatementTag() {
		assertInvalid(mapper("<selcet id='find'>SELECT 1</selcet>"), "Unsupported mapper element: selcet");
	}

	@Test
	public void testRejectsUnsupportedDynamicTagsInsteadOfFlatteningThem() {
		assertInvalid(mapper("<select id='find' resultType='java.lang.Long'>SELECT 1 <unknown>WHERE id = #{id}</unknown></select>"),
			"Unsupported SQL tag: unknown");
		assertInvalid(mapper("<update id='change'>UPDATE users <unknown>name = #{name}</unknown></update>"),
			"Unsupported SQL tag: unknown");
	}

	@Test
	public void testDuplicateIdDoesNotOverwriteFirstStatement() {
		Configuration configuration = new Configuration();
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> parse(configuration, mapper("<delete id='remove'>DELETE FROM users WHERE id = 1</delete><delete id='remove'>DELETE FROM users</delete>")));
		assertTrue(error.getMessage().contains("Duplicate mapped statement ID: example.Mapper.remove"));
		assertEquals("DELETE FROM users WHERE id = 1", configuration.getMappedStatement("example.Mapper.remove")
			.getSqlSource().getBoundSql(null).getSql());
	}

	@Test
	public void testXmlAndAnnotationConflictIsRejected() {
		Configuration configuration = new Configuration();
		configuration.addMapper(AnnotatedMapper.class);
		String id = AnnotatedMapper.class.getName() + ".find";
		MappedStatement original = configuration.getMappedStatement(id);
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> parse(configuration, "<mapper namespace='" + AnnotatedMapper.class.getName()
				+ "'><select id='find' resultType='java.lang.Integer'>SELECT 2</select></mapper>"));
		assertTrue(error.getMessage().contains(id));
		assertSame(original, configuration.getMappedStatement(id));
	}

	@Test
	public void testMalformedXmlPreservesParserCause() {
		RuntimeException error = assertThrows(RuntimeException.class,
			() -> parse(new Configuration(), "<mapper namespace='example.Mapper'><select></mapper>"));
		assertTrue(error.getCause() instanceof DocumentException);
	}

	private static String mapper(String statements) {
		return "<mapper namespace='example.Mapper'>" + statements + "</mapper>";
	}

	private static void assertInvalid(String xml, String message) {
		Configuration configuration = new Configuration();
		RuntimeException error = assertThrows(RuntimeException.class, () -> parse(configuration, xml));
		assertTrue(error.getMessage(), error.getMessage().contains(message));
	}

	private static void parse(Configuration configuration, String xml) throws Exception {
		try (ByteArrayInputStream input = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))) {
			new XMLMapperBuilder(configuration, input).parse();
		}
	}
}
