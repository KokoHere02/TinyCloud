package org.batis.scripting.xmltags;

import org.batis.mapping.BoundSql;
import org.batis.mapping.SqlParser;
import org.batis.mapping.SqlSource;
import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/29
 */
public class DynamicSqlSource implements SqlSource {

	private final SqlNode rootSqlNode;

	public DynamicSqlSource(SqlNode rootSqlNode) {
		this.rootSqlNode = rootSqlNode;
	}

	@Override
	public BoundSql getBoundSql(Object parameterObject) {
		DynamicContext context = new DynamicContext(parameterObject);
		rootSqlNode.apply(context);
		BoundSql boundSql = SqlParser.parse(context.getSql(), parameterObject);
		return new BoundSql(
			boundSql.getSql(),
			boundSql.getParameterMappings(),
			parameterObject,
			context.getAdditionalParameters()
		);
	}

}