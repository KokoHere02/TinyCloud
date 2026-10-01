package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class StringTypeHandler implements TypeHandler<String> {

	@Override
	public void setParameter(PreparedStatement ps, int index, String value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType: Types.VARCHAR);
		} else {
			ps.setString(index, value);
		}
	}

	@Override
	public String getResult(ResultSet resultSet, String column) throws SQLException {
		return resultSet.getString(column);
	}

	@Override
	public String getResult(ResultSet rs, int columnIndex) throws SQLException {
		return rs.getString(columnIndex);
	}

}