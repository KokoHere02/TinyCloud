package org.batis.mapping;

/**
 * @author hch
 * @date 2026/9/29
 */
public interface SqlSource {

	BoundSql getBoundSql(Object parameterObject);

}
