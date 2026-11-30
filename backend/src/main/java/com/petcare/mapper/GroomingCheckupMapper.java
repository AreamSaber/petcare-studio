package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.petcare.entity.GroomingCheckup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface GroomingCheckupMapper extends BaseMapper<GroomingCheckup> {

    IPage<GroomingCheckup> selectAbnormalCheckupPage(IPage<GroomingCheckup> page,
                                                     @Param("followUpStatus") String followUpStatus);
}
