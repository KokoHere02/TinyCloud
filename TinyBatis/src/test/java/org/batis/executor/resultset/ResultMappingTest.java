package org.batis.executor.resultset;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.batis.mapping.MappedStatement;
import org.batis.mapping.ResultMap;
import org.batis.mapping.ResultMapping;
import org.batis.scripting.defaults.DefaultParameterHandler;
import org.batis.type.CharacterTypeHandler;
import org.batis.type.TypeHandlerRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class ResultMappingTest {
    public static class Row {
        private Integer age;
        private String name;
        private BigDecimal amount;
        private LocalDate birthday;
        private LocalDateTime created;
        private Character grade;
        private Boolean active;
        private Double score;
    }

    public static class PrimitiveRow {
        private int age;
    }

    private Connection connection;
    private final TypeHandlerRegistry registry = new TypeHandlerRegistry();

    @Before
    public void setUp() throws Exception {
        connection = DriverManager.getConnection("jdbc:h2:mem:result_mapping_" + UUID.randomUUID());
    }

    @After
    public void tearDown() throws Exception {
        if (connection != null) connection.close();
    }

    @Test
    public void automaticallyMapsDatesDecimalsAndOtherRegisteredTypes() throws Exception {
        List<Row> rows = query("SELECT 18 AS \"age\", '' AS \"name\", "
            + "CAST(12.34 AS DECIMAL(8,2)) AS \"amount\", DATE '2024-02-29' AS \"birthday\", "
            + "TIMESTAMP '2026-10-01 12:34:56.123456' AS \"created\", "
            + "'A' AS \"grade\", FALSE AS \"active\", 1.25 AS \"score\"", Row.class, null);
        assertEquals(1, rows.size());
        Row row = rows.get(0);
        assertEquals(Integer.valueOf(18), row.age);
        assertEquals("", row.name);
        assertEquals(new BigDecimal("12.34"), row.amount);
        assertEquals(LocalDate.of(2024, 2, 29), row.birthday);
        assertEquals(LocalDateTime.of(2026, 10, 1, 12, 34, 56, 123456000), row.created);
        assertEquals(Character.valueOf('A'), row.grade);
        assertEquals(Boolean.FALSE, row.active);
        assertEquals(Double.valueOf(1.25), row.score);
    }

    @Test
    public void explicitResultMapMapsDifferentColumnNamesAndKeepsEveryRow() throws Exception {
        ResultMap map = new ResultMap("user", Row.class, List.of(
            new ResultMapping("DB_AGE", "age"), new ResultMapping("DB_NAME", "name")));
        List<Row> rows = query("SELECT 18 AS db_age, 'Alice' AS db_name "
            + "UNION ALL SELECT 20, 'Bob' ORDER BY db_age", Row.class, map);
        assertEquals(2, rows.size());
        assertEquals(Integer.valueOf(18), rows.get(0).age);
        assertEquals("Alice", rows.get(0).name);
        assertEquals(Integer.valueOf(20), rows.get(1).age);
        assertEquals("Bob", rows.get(1).name);
        assertNotSame(rows.get(0), rows.get(1));
    }

    @Test
    public void bothMappingPathsPreserveNullForWrapperFields() throws Exception {
        ResultMap map = new ResultMap("nullable", Row.class, List.of(
            new ResultMapping("age", "age"), new ResultMapping("name", "name")));
        for (ResultMap mode : Arrays.asList(null, map)) {
            List<Row> rows = query("SELECT CAST(NULL AS INT) AS \"age\", "
                + "CAST(NULL AS VARCHAR) AS \"name\"", Row.class, mode);
            assertEquals(1, rows.size());
            assertNull(rows.get(0).age);
            assertNull(rows.get(0).name);
        }
    }

    @Test
    public void automaticMappingReportsNullPrimitiveFieldClearly() {
        assertPrimitiveNull(null);
    }

    @Test
    public void explicitMappingReportsNullPrimitiveFieldClearly() {
        assertPrimitiveNull(new ResultMap("primitive", PrimitiveRow.class,
            List.of(new ResultMapping("age", "age"))));
    }

    private void assertPrimitiveNull(ResultMap map) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> query("SELECT CAST(NULL AS INT) AS \"age\"", PrimitiveRow.class, map));
        assertTrue(error.getMessage().contains("SQL NULL"));
        assertTrue(error.getMessage().contains("age"));
        assertTrue(error.getMessage().contains("int"));
    }

    @Test
    public void bothMappingPathsAcceptZeroForPrimitiveFields() throws Exception {
        ResultMap map = new ResultMap("primitive", PrimitiveRow.class,
            List.of(new ResultMapping("age", "age")));
        for (ResultMap mode : Arrays.asList(null, map)) {
            List<PrimitiveRow> rows = query("SELECT 0 AS \"age\"", PrimitiveRow.class, mode);
            assertEquals(1, rows.size());
            assertEquals(0, rows.get(0).age);
        }
    }

    @Test
    public void scalarReadsFirstColumnAndSupportsNewSimpleTypes() throws Exception {
        assertEquals(List.of('A'), query("SELECT 'A', 'ignored'", Character.class, null));
        assertEquals(List.of(1.25), query("SELECT 1.25", double.class, null));
        assertEquals(List.of(new BigDecimal("12.34")),
            query("SELECT CAST(12.34 AS DECIMAL(8,2))", BigDecimal.class, null));
        assertEquals(List.of(LocalDate.of(2024, 2, 29)),
            query("SELECT DATE '2024-02-29'", LocalDate.class, null));
        assertEquals(List.of(LocalDateTime.of(2026, 10, 1, 0, 0)),
            query("SELECT TIMESTAMP '2026-10-01 00:00:00'", LocalDateTime.class, null));
        assertThrows(IllegalArgumentException.class,
            () -> query("SELECT CAST(NULL AS DOUBLE)", double.class, null));
    }

    @Test
    public void emptyResultDoesNotCreateBean() throws Exception {
        ResultMap map = new ResultMap("empty", Row.class,
            List.of(new ResultMapping("age", "age")));
        for (ResultMap mode : Arrays.asList(null, map)) {
            assertTrue(query("SELECT 1 AS \"age\" WHERE 1 = 0", Row.class, mode).isEmpty());
        }
    }

    @Test
    public void parameterBindingPreservesOrderValuesAndNull() throws Exception {
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT CAST(? AS INT), CAST(? AS VARCHAR), CAST(? AS VARCHAR), "
                + "CAST(? AS DATE), CAST(? AS BOOLEAN), CAST(? AS CHAR)")) {
            new DefaultParameterHandler(Arrays.asList(42, "", null,
                LocalDate.of(2024, 2, 29), false, 'A'), registry).setParameters(ps);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(42, rs.getInt(1));
                assertEquals("", rs.getString(2));
                assertNull(rs.getString(3));
                assertEquals(LocalDate.of(2024, 2, 29), rs.getObject(4, LocalDate.class));
                assertEquals(Boolean.FALSE, rs.getObject(5));
                assertEquals("A", rs.getString(6));
            }
        }
    }

    @Test
    public void characterRejectsEmptyAndMultipleCharacters() throws Exception {
        CharacterTypeHandler handler = new CharacterTypeHandler();
        for (String sql : List.of("SELECT '' AS v", "SELECT 'AB' AS v")) {
            try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
                assertTrue(rs.next());
                assertThrows(SQLException.class, () -> handler.getResult(rs, 1));
                assertThrows(SQLException.class, () -> handler.getResult(rs, "V"));
            }
        }
    }

    private <T> List<T> query(String sql, Class<?> type, ResultMap map) throws Exception {
        MappedStatement mapped = new MappedStatement("test.mapping", sql, type);
        mapped.setResultMap(map);
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            return new DefaultResultSetHandler(registry).handleResultSets(rs, mapped);
        }
    }
}
