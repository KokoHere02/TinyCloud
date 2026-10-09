package org.springframework.batis.testfixture;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.batis.annotations.Mapper;
import org.batis.annotations.Param;
import org.batis.annotations.Select;
import org.batis.datasource.UnpooledDataSource;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;

public class MapperFixtures {

	@Mapper
	public interface UserMapper {
		@Select("SELECT name FROM users WHERE id = #{id}")
		String findName(@Param("id") long id);
	}

	public interface UnmarkedMapper {
	}

	@Mapper
	public static class MarkedClass {
	}

	@Mapper
	public @interface MarkedAnnotation {
	}

	public static class UserService {
		@Autowired
		private UserMapper mapper;

		public String findName(long id) {
			return mapper.findName(id);
		}

		public UserMapper getMapper() {
			return mapper;
		}
	}

	public static class TestDataSource extends UnpooledDataSource implements DisposableBean {
		private final List<Connection> connections = new ArrayList<>();

		public TestDataSource() {
			setUrl("jdbc:h2:mem:mapper_integration_" + UUID.randomUUID());
		}

		@Override
		public Connection getConnection() throws SQLException {
			Connection connection = super.getConnection();
			connections.add(connection);
			return connection;
		}

		@Override
		public void destroy() throws SQLException {
			SQLException failure = null;
			for (Connection connection : connections) {
				try {
					connection.close();
				} catch (SQLException exception) {
					if (failure == null) {
						failure = exception;
					} else {
						failure.addSuppressed(exception);
					}
				}
			}
			connections.clear();
			if (failure != null) {
				throw failure;
			}
		}
	}
}
