package org.batis.example;

import org.batis.entity.User;

public interface UserMapper {

	User selectOne(User condition);
}
