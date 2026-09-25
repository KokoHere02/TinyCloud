package org.batis;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.batis.entity.User;

public class JdbcDemo {

	static final String querySql = "SELECT id, name, age FROM user WHERE id = ?";

	public static void main(String[] args) {
		String url = "jdbc:mysql://localhost:3306/tiny_batis"
			+ "?useSSL=false"
			+ "&serverTimezone=Asia/Shanghai"
			+ "&characterEncoding=utf8";

		String username = "root";
		String password = "root";

		String sql = "SELECT id, name, age FROM user WHERE id = ?";

//		selectById(url, username, password, sql);
		String updateSql = "UPDATE user SET age = ? WHERE id = ?";
		updateSql(url, username, password, updateSql);
	}

	private static void updateSql(String url, String username, String password, String sql) {
		try (
			Connection connection = DriverManager.getConnection(url, username, password);
		) {
			System.out.println("修改前：");
			printUser(connection, querySql, 1L);

			connection.setAutoCommit(false);

			try {

				try (PreparedStatement statement = connection.prepareStatement(sql)) {
					statement.setInt(1, 99);
					statement.setLong(2, 1L);
					int rows = statement.executeUpdate();
					System.out.println("更新行数：" + rows);
				}
				// 4. 查询事务中的数据
				System.out.println("更新后，rollback 前：");
				printUser(connection, querySql, 1L);

				// 5. 回滚事务
				connection.rollback();

				System.out.println("执行 rollback");

				// 6. 再次查询，确认恢复
				System.out.println("rollback 后：");
				printUser(connection, querySql, 1L);

			} catch (Exception e) {
				connection.rollback();
				throw e;
			} finally {
				connection.setAutoCommit(true);
			}

		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	private static void selectById(String url, String username, String password, String sql) {
		try (
			Connection connection = DriverManager.getConnection(url, username, password);
			PreparedStatement statement = connection.prepareStatement(sql);
			) {
			statement.setLong(1,1L);

			try (ResultSet resultSet = statement.executeQuery()) {
				if (resultSet.next()) {
					Long id = resultSet.getLong("id");
					String name = resultSet.getString("name");
					Integer age = resultSet.getInt("age");

					User user = new User();
					user.setId(id);
					user.setName(name);
					user.setAge(age);

					System.out.println(user);
				}
			}

		} catch (SQLException e) {
			e.printStackTrace();
		}
	}
	private static void printUser(
		Connection connection,
		String sql,
		Long id
	) throws SQLException {

		try (PreparedStatement statement =
			     connection.prepareStatement(sql)) {

			statement.setLong(1, id);

			try (ResultSet resultSet = statement.executeQuery()) {

				if (resultSet.next()) {
					System.out.println(
						"id=" + resultSet.getLong("id")
							+ ", name=" + resultSet.getString("name")
							+ ", age=" + resultSet.getInt("age")
					);
				}
			}
		}
	}


}