package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class DoubleTypeHandler implements TypeHandler<Double>{

	@Override
	public void setParameter(PreparedStatement ps, int index, Double value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType: Types.DOUBLE);
		} else {
			ps.setDouble(index, value);
		}
	}

	@Override
	public Double getResult(ResultSet resultSet, String column) throws SQLException {
		double resultSetDouble = resultSet.getDouble(column);
		return resultSet.wasNull() ? null:resultSetDouble;
	}

	@Override
	public Double getResult(ResultSet rs, int columnIndex) throws SQLException {
		double resultSetDouble = rs.getDouble(columnIndex);
		return rs.wasNull() ? null:resultSetDouble;
	}

}