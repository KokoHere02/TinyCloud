package org.batis.executor.resultset;

import java.sql.ResultSet;
import java.util.List;

import org.batis.mapping.MappedStatement;

/**
 * @author hch
 * @date 2026/9/29
 */
public interface ResultSetHandler {
	<T> List<T> handleResultSets(ResultSet resultSet, MappedStatement mappedStatement) throws Exception;
}
