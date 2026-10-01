package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * @author hch
 * @date 2026/10/1
 */
public interface TypeHandler<T> {

	void setParameter(
		PreparedStatement ps,
		int index,
		T value,
		Integer jdbcType
	) throws SQLException;

	T getResult(ResultSet resultSet, String column) throws SQLException;

	T getResult(ResultSet rs, int columnIndex) throws SQLException;
}
