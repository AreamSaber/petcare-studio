package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.GroomerSchedule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface GroomerScheduleMapper extends BaseMapper<GroomerSchedule> {

    GroomerSchedule selectByGroomerAndDateForUpdate(@Param("groomerId") Long groomerId,
                                                     @Param("workDate") LocalDate workDate);

    List<GroomerSchedule> selectByIdsOrderedForUpdate(@Param("ids") List<Long> ids);

    GroomerSchedule selectRawByGroomerAndDate(@Param("groomerId") Long groomerId,
                                              @Param("workDate") LocalDate workDate);

    int restoreSchedule(GroomerSchedule schedule);
}
