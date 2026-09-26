package org.batis.example;

import org.batis.entity.User;
import org.batis.mapping.MappedStatement;
import org.batis.session.Configuration;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MappedStatementTest {

	void test() {
		Configuration configuration = new Configuration();

		MappedStatement mappedStatement =
			new MappedStatement(
				"org.batis.example.UserMapper.selectById",
				"SELECT id, name, age FROM user WHERE id = #{id}",
				User.class
			);

		configuration.addMappedStatement(mappedStatement);
	}

}
