package org.springframework.batis.scanfixture.alpha;

import org.batis.annotations.Mapper;
import org.batis.annotations.Select;
import org.springframework.batis.annotation.MapperScan;

public class AlphaFixtures {
    @Mapper
    public interface AlphaMapper {
        @Select("SELECT name FROM users WHERE id = 1")
        String findName();
    }

    public interface UnmarkedMapper {}

    @Mapper
    public static class MarkedClass {}

    @MapperScan
    public static class DefaultConfig {}

    @MapperScan
    @MapperScan(basePackages = "org.springframework.batis.scanfixture.beta")
    public static class MixedDefaultConfig {}
}
