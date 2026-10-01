package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;

/**
 * @author hch
 * @date 2026/10/1
 */
public class LocalDateTimeTypeHandler implements TypeHandler<LocalDateTime>{

	@Override
	public void setParameter(PreparedStatement ps, int index, LocalDateTime value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType : Types.TIMESTAMP);
		} else {
			 ps.setTimestamp(index, Timestamp.valueOf(value));
		}
	}

	@Override
	public LocalDateTime getResult(ResultSet resultSet, String column) throws SQLException {
		Timestamp timestamp = resultSet.getTimestamp(column);
		return resultSet.wasNull() ? null:timestamp.toLocalDateTime();
	}

	@Override
	public LocalDateTime getResult(ResultSet rs, int columnIndex) throws SQLException {
		Timestamp timestamp = rs.getTimestamp(columnIndex);
		return rs.wasNull() ? null:timestamp.toLocalDateTime();
	}

}