package org.springframework.batis.scanfixture.beta;

import org.batis.annotations.Mapper;
import org.batis.annotations.Select;

@Mapper
public interface BetaMapper {
    @Select("SELECT COUNT(*) FROM users")
    int countUsers();
}
