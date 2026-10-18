package org.springframework.example.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.example.entity.User;
import org.springframework.example.mapper.UserMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author hch
 * @date 2026/10/18
 */
@Component
public class UserServiceV2 {

	@Autowired
	private UserMapper userMapper;

	public List<User> findAll() {
		return userMapper.selectAll();
	}

	@Transactional
	public void deleteById(int id) {
		userMapper.removeById(id);
	}

	@Transactional
	public int insert(User user) {
		return userMapper.insert(user);
	}

	@Transactional
	public int updateById(User user) {
		return userMapper.update(user);
	}

}