package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class LongTypeHandler implements TypeHandler<Long>{

	@Override
	public void setParameter(PreparedStatement ps, int index, Long value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null? jdbcType: Types.BIGINT);
		} else {
			ps.setLong(index, value);
		}
	}

	@Override
	public Long getResult(ResultSet resultSet, String column) throws SQLException {
		long aLong = resultSet.getLong(column);
		return resultSet.wasNull() ? null:aLong;
	}

	@Override
	public Long getResult(ResultSet rs, int columnIndex) throws SQLException {
		long aLong = rs.getLong(columnIndex);
		return rs.wasNull() ? null:aLong;
	}

}