package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.SysNotification;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysNotificationMapper extends BaseMapper<SysNotification> {

    int insertIgnore(SysNotification notification);
}
