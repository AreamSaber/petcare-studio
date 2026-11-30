package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.HealthReminder;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface HealthReminderMapper extends BaseMapper<HealthReminder> {
}
