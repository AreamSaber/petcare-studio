package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.AppointmentItem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AppointmentItemMapper extends BaseMapper<AppointmentItem> {
}
