package org.springframework.boot.autoconfigure.batis.fixture;

import org.batis.annotations.Insert;
import org.batis.annotations.Mapper;
import org.batis.annotations.Param;
import org.batis.annotations.Select;

@Mapper
public interface UserMapper {
    @Select("SELECT name FROM users WHERE id = #{id}")
    String findName(@Param("id") long id);

    @Insert("INSERT INTO users (id, name) VALUES (#{id}, #{name})")
    int insert(@Param("id") long id, @Param("name") String name);
}
