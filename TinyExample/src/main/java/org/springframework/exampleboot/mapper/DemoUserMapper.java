package org.springframework.exampleboot.mapper;

import org.batis.annotations.Insert;
import org.batis.annotations.Mapper;
import org.batis.annotations.Param;
import org.batis.annotations.Select;

@Mapper
public interface DemoUserMapper {
    @Insert("INSERT INTO tinyboot_demo_users (id, name) VALUES (#{id}, #{name})")
    int insert(@Param("id") long id, @Param("name") String name);

    @Select("SELECT name FROM tinyboot_demo_users WHERE id = #{id}")
    String findName(@Param("id") long id);
}
