package org.batis.type;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;

/**
 * @author hch
 * @date 2026/10/1
 */
public class LocalDateTypeHandler implements TypeHandler<LocalDate>{

	@Override
	public void setParameter(PreparedStatement ps, int index, LocalDate value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType: Types.DATE);
		} else {
			ps.setDate(index, Date.valueOf(value));
		}
	}

	@Override
	public LocalDate getResult(ResultSet resultSet, String column) throws SQLException {
		Date date = resultSet.getDate(column);
		return resultSet.wasNull() ? null:date.toLocalDate();
	}

	@Override
	public LocalDate getResult(ResultSet rs, int columnIndex) throws SQLException {
		Date date = rs.getDate(columnIndex);
		return rs.wasNull() ? null:date.toLocalDate();
	}

}