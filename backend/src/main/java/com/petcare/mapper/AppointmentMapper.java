package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.Appointment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface AppointmentMapper extends BaseMapper<Appointment> {

    List<Appointment> selectActiveByGroomerAndDate(@Param("groomerId") Long groomerId,
                                                   @Param("appointmentDate") LocalDate appointmentDate);

    long countActiveByPetId(@Param("petId") Long petId);

    long countByPetIdAndGroomerId(@Param("petId") Long petId, @Param("groomerId") Long groomerId);
}
