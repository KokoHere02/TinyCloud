package org.batis.executor.parameter;

import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * @author hch
 * @date 2026/9/26
 */
public interface ParameterHandler {

	void setParameters(PreparedStatement ps) throws SQLException;
}
