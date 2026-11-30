package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.Pet;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PetMapper extends BaseMapper<Pet> {

    Pet selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM pet WHERE id = #{id} LIMIT 1")
    Pet selectByIdIncludeDeleted(@Param("id") Long id);

    @Select("<script>"
            + "SELECT * FROM pet "
            + "<choose>"
            + "<when test='ids != null and !ids.isEmpty()'>"
            + "WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>WHERE 1 = 0</otherwise>"
            + "</choose>"
            + "</script>")
    List<Pet> selectBatchIdsIncludeDeleted(@Param("ids") Collection<Long> ids);
}
