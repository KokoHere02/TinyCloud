package org.batis.type;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * @author hch
 * @date 2026/10/1
 */
public class CharacterTypeHandler implements TypeHandler<Character>{

	@Override
	public void setParameter(PreparedStatement ps, int index, Character value, Integer jdbcType) throws SQLException {
		if (value == null) {
			ps.setNull(index, jdbcType != null ? jdbcType: Types.CHAR);
		} else {
			ps.setString(index, value.toString());
		}
	}

	@Override
	public Character getResult(ResultSet resultSet, String column) throws SQLException {
		return toCharacter(resultSet.getString(column));
	}

	@Override
	public Character getResult(ResultSet rs, int columnIndex) throws SQLException {
		return toCharacter(rs.getString(columnIndex));
	}

	private Character toCharacter(String value) throws SQLException {
		if (value == null) {
			return null;
		}
		if (value.length() != 1) {
			throw new SQLException(
				"Expected one character, but string length was " + value.length()
			);
		}
		return value.charAt(0);
	}

}