package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class BooleanTypeHandler implements TypeHandler<Boolean>{

	@Override
	public void setParameter(PreparedStatement ps, int index, Boolean value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType : Types.BOOLEAN);
		} else {
			ps.setBoolean(index, value);
		}
	}

	@Override
	public Boolean getResult(ResultSet resultSet, String column) throws SQLException {
		boolean setBoolean = resultSet.getBoolean(column);
		return resultSet.wasNull() ? null : setBoolean;
	}

	@Override
	public Boolean getResult(ResultSet rs, int columnIndex) throws SQLException {
		boolean setBoolean = rs.getBoolean(columnIndex);
		return rs.wasNull() ? null : setBoolean;
	}

}