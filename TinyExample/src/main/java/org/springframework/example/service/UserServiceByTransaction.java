package org.springframework.example.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.example.entity.User;
import org.springframework.example.mapper.UserMapper;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author hch
 * @date 2026/10/12
 */
public class UserServiceByTransaction {

	@Autowired
	private UserMapper userMapper;

	/** 从容器获取此 Service 后调用：两次 Mapper 操作在一个事务内一起提交。 */
	@Transactional
	public int insertTwoUsers(User first, User second) {
		return userMapper.insert(first) + userMapper.insert(second);
	}

	/** 两次插入都执行后抛异常：事务拦截器会把两条记录一起回滚。 */
	@Transactional
	public void insertTwoUsersAndRollback(User first, User second) {
		userMapper.insert(first);
		userMapper.insert(second);
		throw new IllegalStateException("演示事务回滚：两个用户都不会保存");
	}
}
