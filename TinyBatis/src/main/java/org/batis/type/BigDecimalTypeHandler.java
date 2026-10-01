package org.batis.type;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class BigDecimalTypeHandler implements TypeHandler<BigDecimal>{

	@Override
	public void setParameter(PreparedStatement ps, int index, BigDecimal value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType: Types.DECIMAL);
		} else {
			ps.setBigDecimal(index, value);
		}
	}

	@Override
	public BigDecimal getResult(ResultSet resultSet, String column) throws SQLException {
		return resultSet.getBigDecimal(column);
	}

	@Override
	public BigDecimal getResult(ResultSet rs, int columnIndex) throws SQLException {
		return rs.getBigDecimal(columnIndex);
	}

}