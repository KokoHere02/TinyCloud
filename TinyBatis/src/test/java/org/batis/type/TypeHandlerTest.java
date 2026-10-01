package org.batis.type;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.UUID;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import static org.junit.Assert.*;

/** Runs the same JDBC contract against every registered Java type. */
@RunWith(Parameterized.class)
public class TypeHandlerTest {
    @Parameterized.Parameters(name = "{0}")
    public static Collection<Object[]> types() {
        return Arrays.asList(new Object[][] {
            {Integer.class, "INTEGER", Types.INTEGER, 42, 0},
            {int.class, "INTEGER", Types.INTEGER, 42, 0},
            {Long.class, "BIGINT", Types.BIGINT, 5000000000L, 0L},
            {long.class, "BIGINT", Types.BIGINT, 5000000000L, 0L},
            {Double.class, "DOUBLE", Types.DOUBLE, 1.25, 0.0},
            {double.class, "DOUBLE", Types.DOUBLE, 1.25, 0.0},
            {Boolean.class, "BOOLEAN", Types.BOOLEAN, true, false},
            {boolean.class, "BOOLEAN", Types.BOOLEAN, true, false},
            {Character.class, "CHAR(1)", Types.CHAR, 'A', ' '},
            {char.class, "CHAR(1)", Types.CHAR, 'A', ' '},
            {String.class, "VARCHAR(30)", Types.VARCHAR, "hello", ""},
            {BigDecimal.class, "DECIMAL(18,2)", Types.DECIMAL,
                new BigDecimal("123456789.12"), new BigDecimal("0.00")},
            {LocalDate.class, "DATE", Types.DATE,
                LocalDate.of(2024, 2, 29), LocalDate.of(1970, 1, 1)},
            {LocalDateTime.class, "TIMESTAMP(9)", Types.TIMESTAMP,
                LocalDateTime.of(2026, 10, 1, 12, 34, 56, 123456789),
                LocalDateTime.of(1970, 1, 1, 0, 0)}
        });
    }

    private final Class<?> javaType;
    private final String sqlType;
    private final int jdbcType;
    private final Object sample;
    private final Object zeroOrEmpty;

    public TypeHandlerTest(Class<?> javaType, String sqlType, int jdbcType,
                           Object sample, Object zeroOrEmpty) {
        this.javaType = javaType;
        this.sqlType = sqlType;
        this.jdbcType = jdbcType;
        this.sample = sample;
        this.zeroOrEmpty = zeroOrEmpty;
    }

    @Test
    public void readsValuesAndNullByBothLabelAndIndex() throws Exception {
        // Seed with plain JDBC, so a matching bug in handler write/read cannot hide.
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE samples (id INT, v " + sqlType + ")");
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO samples VALUES (?, ?)")) {
                Object[] values = {null, sample, zeroOrEmpty, null};
                for (int i = 0; i < values.length; i++) {
                    insert.setInt(1, i);
                    insert.setObject(2, values[i]);
                    insert.executeUpdate();
                }
            }
            TypeHandler<?> handler = new TypeHandlerRegistry().getTypeHandle(javaType);
            for (boolean byLabel : new boolean[] {true, false}) {
                try (ResultSet rs = statement.executeQuery("SELECT v FROM samples ORDER BY id")) {
                    for (Object expected : new Object[] {null, sample, zeroOrEmpty, null}) {
                        assertTrue(rs.next());
                        assertEquals(expected, byLabel ? handler.getResult(rs, "V") : handler.getResult(rs, 1));
                    }
                    assertFalse(rs.next());
                }
            }
        }
    }

    @Test
    public void writesValueAndNullWithDefaultJdbcType() throws Exception {
        assertWrites(null);
    }

    @Test
    public void writesValueAndNullWithExplicitJdbcType() throws Exception {
        assertWrites(jdbcType);
    }

    private void assertWrites(Integer explicitType) throws Exception {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE samples (v " + sqlType + ")");
            for (Object value : new Object[] {sample, zeroOrEmpty, null}) {
                statement.executeUpdate("DELETE FROM samples");
                try (PreparedStatement insert = connection.prepareStatement("INSERT INTO samples VALUES (?)")) {
                    setValue(new TypeHandlerRegistry().getTypeHandle(javaType), insert, value, explicitType);
                    assertEquals(1, insert.executeUpdate());
                }
                try (ResultSet rs = statement.executeQuery("SELECT v FROM samples")) {
                    assertTrue(rs.next());
                    Object actual = rs.getObject(1);
                    if (value instanceof Character) actual = rs.getString(1).charAt(0);
                    if (value instanceof LocalDate) actual = rs.getObject(1, LocalDate.class);
                    if (value instanceof LocalDateTime) actual = rs.getObject(1, LocalDateTime.class);
                    assertEquals(value, actual);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void setValue(TypeHandler<T> handler, PreparedStatement ps,
                                     Object value, Integer jdbcType) throws SQLException {
        handler.setParameter(ps, 1, (T) value, jdbcType);
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection("jdbc:h2:mem:handler_" + UUID.randomUUID());
    }
}
