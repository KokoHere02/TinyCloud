package org.springframework.example.service;

import java.io.InputStream;
import java.util.List;

import org.batis.builder.xml.XMLConfigBuilder;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.batis.session.SqlSessionFactoryBuilder;

import org.springframework.example.entity.User;
import org.springframework.example.mapper.UserMapper;
import org.springframework.stereotype.Component;

/**
 * @author hch
 * @date 2026/10/7
 */
@Component("UserServiceV1")
public class UserServiceV1 {

	private final SqlSessionFactory sessionFactory =
		builderSqlSessionFactory();

	public List<User> findAll() {

		try (SqlSession session = sessionFactory.openSession()) {
			UserMapper mapper = session.getMapper(UserMapper.class);
			return mapper.selectAll();
		}
	}

	public void deleteById(int id) {
		try (SqlSession session = sessionFactory.openSession(true)) {
			UserMapper mapper = session.getMapper(UserMapper.class);
			mapper.removeById(id);
		}
	}

	public int insert(User user) {
		try (SqlSession session = sessionFactory.openSession(true)) {
			UserMapper mapper = session.getMapper(UserMapper.class);
			return mapper.insert(user);
		}
	}

	public int updateById(User user) {
		try (SqlSession session = sessionFactory.openSession(true)) {
			UserMapper mapper = session.getMapper(UserMapper.class);
			return mapper.update(user);
		}
	}

	private SqlSessionFactory builderSqlSessionFactory(){
		InputStream inputStream =
			Thread.currentThread()
				.getContextClassLoader()
				.getResourceAsStream("tinybatis-config.xml");
		Configuration configuration =
			new XMLConfigBuilder(inputStream, new Configuration()).parse();
		configuration.addMapper(UserMapper.class);
		SqlSessionFactoryBuilder sessionFactoryBuilder = new SqlSessionFactoryBuilder();
		return sessionFactoryBuilder.build(configuration);
	}

}