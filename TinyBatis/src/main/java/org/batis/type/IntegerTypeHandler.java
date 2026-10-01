package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class IntegerTypeHandler implements TypeHandler<Integer>{

	@Override
	public void setParameter(
		PreparedStatement ps,
		int index,
		Integer value,
		Integer jdbcType
	) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType : Types.INTEGER);
		} else {
			ps.setInt(index, value);
		}
	}

	@Override
	public Integer getResult(ResultSet resultSet, String column) throws SQLException {
		int value = resultSet.getInt(column);
		return resultSet.wasNull() ? null : value;
	}

	@Override
	public Integer getResult(ResultSet rs, int columnIndex) throws SQLException {
		int value = rs.getInt(columnIndex);
		return rs.wasNull() ? null : value;
	}

}