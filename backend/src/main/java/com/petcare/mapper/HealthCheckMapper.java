package com.petcare.mapper;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface HealthCheckMapper {

    Integer pingDatabase();

    Integer countTables();
}
