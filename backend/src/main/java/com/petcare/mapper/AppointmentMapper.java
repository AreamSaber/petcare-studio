package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.Appointment;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface AppointmentMapper extends BaseMapper<Appointment> {

    List<Appointment> selectActiveByGroomerAndDate(@Param("groomerId") Long groomerId,
                                                   @Param("appointmentDate") LocalDate appointmentDate);

    List<Appointment> selectActiveByPetAndDate(@Param("petId") Long petId,
                                               @Param("appointmentDate") LocalDate appointmentDate);

    List<GroomerDateOrderCount> countActiveGroupedByGroomerAndDate(@Param("startDate") LocalDate startDate,
                                                                   @Param("endDate") LocalDate endDate,
                                                                   @Param("groomerIds") Collection<Long> groomerIds);

    long countActiveByPetId(@Param("petId") Long petId);

    long countByPetIdAndGroomerId(@Param("petId") Long petId, @Param("groomerId") Long groomerId);

    long countGroomerOverlap(@Param("groomerId") Long groomerId,
                             @Param("appointmentDate") LocalDate appointmentDate,
                             @Param("startTime") LocalTime startTime,
                             @Param("endTime") LocalTime endTime,
                             @Param("excludeId") Long excludeId);

    long countPetOverlap(@Param("petId") Long petId,
                         @Param("appointmentDate") LocalDate appointmentDate,
                         @Param("startTime") LocalTime startTime,
                         @Param("endTime") LocalTime endTime,
                         @Param("excludeId") Long excludeId);

    List<Appointment> selectExpiredPendingPay();

    @Data
    class GroomerDateOrderCount {
        private Long groomerId;
        private LocalDate appointmentDate;
        private Integer orderCount;
    }
}
