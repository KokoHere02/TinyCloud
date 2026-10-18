package org.springframework.example.mapper;

import java.util.List;

import org.batis.annotations.Delete;
import org.batis.annotations.Insert;
import org.batis.annotations.Mapper;
import org.batis.annotations.Update;
import org.batis.annotations.Param;
import org.batis.annotations.Select;

import org.springframework.example.entity.User;

/**
 * @author hch
 * @date 2026/10/7
 */
@Mapper
public interface UserMapper {

	@Select("select * from user")
	List<User> selectAll();

	@Select("select * from user where id = #{id}")
	List<User> selectById(@Param("id") int id);

	@Delete("delete from user where id = #{id}")
	int removeById(@Param("id") int id);

	@Insert("insert into user (id, name, age) values (#{id}, #{name}, #{age})")
	int insert(User user);

	@Update("update user set name = #{name}, age = #{age} where id = #{id}")
	int update(User user);
}